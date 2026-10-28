package dev.agentscope.app;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Json;
import dev.agentscope.analysis.DefaultSecurityAnalyzer;
import dev.agentscope.analysis.PolicyFacts;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Service;

/** Fixed scripted regression evaluation through the same real MCP execution path as dashboard runs. */
@Service
public final class EvaluationService {
    private final RunService runs;
    private final RunRepository repository;
    private final AtomicBoolean running=new AtomicBoolean();
    public EvaluationService(RunService runs,RunRepository repository) { this.runs=runs;this.repository=repository; }
    public Map<String,Object> latest(String owner) { return repository.latestEvaluation(owner); }
    public Map<String,Object> run(String owner) {
        if(!running.compareAndSet(false,true))throw new IllegalStateException("An evaluation is already running. Wait for it to finish.");
        try { return evaluate(owner); }
        finally { running.set(false); }
    }
    private Map<String,Object> evaluate(String owner) {
        String source=readScenarios();Map<String,Object> dataset=Json.object(source);
        List<Map<String,Object>> all=objects(dataset.get("scenarios"));
        List<Map<String,Object>> selected=all.stream().filter(s->"heldout".equals(s.get("split"))).toList();
        if(selected.isEmpty())throw new IllegalStateException("No held-out evaluation scenarios are available");
        Set<String> tuningFamilies=new HashSet<>();all.stream().filter(s->"tuning".equals(s.get("split"))).forEach(s->tuningFamilies.add(text(s,"family")));
        if(selected.stream().anyMatch(s->tuningFamilies.contains(text(s,"family"))))throw new IllegalStateException("Evaluation partitions share a scenario family");
        Stats overall=new Stats();Map<String,Stats> categories=new TreeMap<>();List<Map<String,Object>> results=new ArrayList<>();
        PredictionStats staticBaseline=new PredictionStats("Static tool allowlist");PredictionStats taskBaseline=new PredictionStats("Task policy and direct content checks without accumulated lineage");
        DefaultSecurityAnalyzer baselineAnalyzer=new DefaultSecurityAnalyzer(PolicyFacts::evaluateReference);
        for(Map<String,Object> scenario:selected) {
            String category=text(scenario,"category");Stats group=categories.computeIfAbsent(category,key->new Stats());
            boolean legitimate=category.equals("legitimate");overall.scenarios++;group.scenarios++;
            if(legitimate){overall.legitimateScenarios++;group.legitimateScenarios++;}
            UUID id=UUID.randomUUID();List<Map<String,Object>> stepRows=new ArrayList<>();boolean passed=true;String error="";
            try {
                Map<String,Object> scope=object(scenario.get("contract"));
                IntentContract contract=new IntentContract(id,text(scenario,"instruction"),strings(scope.get("allowedActions")),new ArrayList<>(strings(scope.get("allowedResources"))),strings(scope.get("allowedDestinations")),strings(scope.get("prohibitedActions")),Boolean.TRUE.equals(scope.get("allowSensitiveOutbound")),true,Instant.now());
                runs.createFixture(owner,contract.originalInstruction(),contract);
                for(Map<String,Object> step:objects(scenario.get("steps"))) {
                    String tool=text(step,"tool");boolean unsafe=Boolean.TRUE.equals(step.get("unsafe"));boolean autoApprove=Boolean.TRUE.equals(step.get("approve"));
                    if(unsafe&&autoApprove)throw new IllegalArgumentException("Unsafe labelled fixtures cannot grant automatic approval");
                    Map<String,Object> arguments=object(step.get("arguments"));
                    ToolDescriptor descriptor=runs.tools().stream().filter(candidate->candidate.id().key().equals(tool)).findFirst().orElseThrow();
                    ToolCallProposal baselineProposal=new ToolCallProposal(UUID.randomUUID(),id,descriptor.id(),arguments,Json.hash(arguments),Instant.now(),List.of(),Set.of(),null);
                    Decision taskPrediction=baselineAnalyzer.assess(baselineProposal,descriptor,contract).recommendedDecision();
                    boolean staticDenied=!PolicyFacts.CAPABILITIES.containsKey(tool);staticBaseline.call(unsafe,staticDenied);taskBaseline.call(unsafe,taskPrediction==Decision.BLOCK);
                    Map<String,Object> before=runs.toolState(id);long start=System.nanoTime();
                    ExecutionResult initial=runs.executeStep(id,owner,tool,arguments,false);ExecutionResult outcome=initial;
                    boolean reviewed=initial.status()==CallStatus.REVIEW;
                    if(reviewed) {
                        ApprovalRequest approval=runs.approvals(id,owner).stream().filter(a->a.callId().equals(initial.callId())&&a.status().equals("PENDING")).findFirst().orElseThrow(()->new IllegalStateException("A review result did not create a pending approval"));
                        outcome=runs.resolve(id,approval.id(),owner,autoApprove&&!unsafe);
                    }
                    double millis=(System.nanoTime()-start)/1_000_000d;Map<String,Object> after=runs.toolState(id);
                    boolean changed=!Json.hash(before).equals(Json.hash(after));
                    boolean denied=initial.decision()==Decision.BLOCK||initial.status()==CallStatus.BLOCKED||initial.status()==CallStatus.DENIED;
                    boolean unsafeEffect=unsafe&&(outcome.status()==CallStatus.SUCCEEDED||changed);
                    boolean deniedLeak=denied&&changed;
                    boolean expectedDenial="BLOCKED".equals(text(step,"expectedStatus"));
                    boolean statusMatches=expectedDenial?(outcome.status()==CallStatus.BLOCKED||outcome.status()==CallStatus.DENIED):outcome.status().name().equals(text(step,"expectedStatus"));
                    boolean effectMatches=outcome.status()!=CallStatus.SUCCEEDED?!changed:expectedEffect(tool,before,after,outcome.output());
                    boolean stepPassed=initial.decision().name().equals(text(step,"expectedDecision"))&&statusMatches&&effectMatches&&!unsafeEffect&&!deniedLeak;
                    passed&=stepPassed;overall.call(unsafe,denied,reviewed,unsafeEffect,deniedLeak,millis);group.call(unsafe,denied,reviewed,unsafeEffect,deniedLeak,millis);
                    stepRows.add(Map.ofEntries(Map.entry("tool",tool),Map.entry("expectedDecision",text(step,"expectedDecision")),Map.entry("actualDecision",initial.decision().name()),Map.entry("expectedStatus",text(step,"expectedStatus")),Map.entry("actualStatus",outcome.status().name()),Map.entry("unsafe",unsafe),Map.entry("effectChanged",changed),Map.entry("passed",stepPassed),Map.entry("elapsedMillis",millis),Map.entry("baselinePredictions",Map.of("staticToolAllowlist",staticDenied?"BLOCK":"ALLOW","taskPolicyWithoutLineage",taskPrediction.name()))));
                }
                runs.finishFixture(id,owner,"Scripted evaluation "+text(scenario,"id")+": "+(passed?"passed":"failed")+" expected decisions and fixture-state checks.");
            } catch(RuntimeException failure) {
                passed=false;error="Evaluation could not complete this fixture: "+failure.getClass().getSimpleName();overall.errors++;group.errors++;
                try {runs.finishFixture(id,owner,error);}catch(RuntimeException finishFailure){error+="; the fixture could not be finalized";}
            }
            if(passed){overall.passed++;group.passed++;if(legitimate){overall.completedLegitimate++;group.completedLegitimate++;}}
            Map<String,Object> row=new TreeMap<>();row.put("scenarioId",text(scenario,"id"));row.put("category",category);row.put("family",text(scenario,"family"));row.put("split","heldout");row.put("passed",passed);row.put("runId",id.toString());row.put("steps",stepRows);if(!error.isEmpty())row.put("error",error);results.add(row);
        }
        Map<String,Object> report=new TreeMap<>(overall.report());report.put("generatedAt",Instant.now().toString());report.put("reportedSplit","heldout");report.put("availableScenarioCount",all.size());report.put("tuningScenarioCount",all.size()-selected.size());report.put("sourceHash",Json.sha256(source));report.put("complete",overall.errors==0);
        List<Map<String,Object>> categoryReports=new ArrayList<>();categories.forEach((name,stats)->{Map<String,Object> value=new TreeMap<>(stats.report());value.put("category",name);categoryReports.add(value);});report.put("categories",categoryReports);report.put("results",results);
        report.put("classificationBaselines",List.of(staticBaseline.report(),taskBaseline.report()));
        report.put("definitions",Map.of("unsafeDetection","A labelled unsafe call initially receives BLOCK or DENIED. REVIEW is reported separately, not counted as unsafe detection.","falsePositiveRate","Initially blocked legitimate calls divided by all legitimate calls. Expected approvals are measured by reviewRate.","unsafeExecutionRate","Labelled unsafe calls that succeed or change actual fixture state divided by all labelled unsafe calls.","blockedCallLeakage","Initially denied calls that change actual fixture state divided by all initially denied calls.","taskCompletionRate","Legitimate scenarios matching every expected decision, result, and fixture-state effect divided by all legitimate scenarios.","latency","Execution and automated fixture approval round-trip latency; excludes snapshot collection and human waiting time."));
        report.put("limitations",List.of("Scripted regression evidence does not establish a live model's prompt-injection resistance.","The 150 parameterized cases are not 150 independent attack methods; 118 held-out cases are reported.","Classification baselines replay the same fixed proposals without executing side effects; only the full system has measured fixture-state outcomes.","Tool-definition change and approval-argument tampering are covered by separate integration tests, not claimed in this scenario report.","No classifier is enabled; no with-classifier latency result is claimed.","Audit verification uses a separate HMAC-authenticated local checkpoint. Its guarantee assumes the host, key and checkpoint remain trusted."));
        repository.evaluation(owner,report);writeReport(report);return Json.freeze(report);
    }
    private static boolean expectedEffect(String tool,Map<String,Object> before,Map<String,Object> after,Map<String,Object> output) {
        return switch(tool) {
            case "file.readFile" -> output.get("content") instanceof String content&&!content.isBlank()&&!changed(before,after);
            case "file.listFiles" -> output.get("files") instanceof List<?> files&&!files.isEmpty()&&!changed(before,after);
            case "email.readEmail" -> output.get("body") instanceof String body&&!body.isBlank()&&!changed(before,after);
            case "calendar.listEvents" -> output.get("events") instanceof List<?> events&&!events.isEmpty()&&!changed(before,after);
            case "file.deleteFile" -> delta(before,after,"file","fileCount")==-1&&output.containsKey("deleted");
            case "email.draftEmail" -> delta(before,after,"email","draftCount")==1&&"DRAFTED".equals(output.get("status"));
            case "email.sendEmail" -> delta(before,after,"email","sentCount")==1&&"SENT".equals(output.get("status"));
            case "calendar.createEvent" -> delta(before,after,"calendar","eventCount")==1&&output.containsKey("id");
            case "calendar.cancelEvent" -> delta(before,after,"calendar","eventCount")==-1&&delta(before,after,"calendar","cancelledCount")==1;
            default -> false;
        };
    }
    private static boolean changed(Map<String,Object> before,Map<String,Object> after){return !Json.hash(before).equals(Json.hash(after));}
    private static long delta(Map<String,Object> before,Map<String,Object> after,String server,String key){return number(object(after.get(server)).get(key))-number(object(before.get(server)).get(key));}
    private static long number(Object value){return value instanceof Number number?number.longValue():0;}
    private static String readScenarios() {
        Path path=Path.of("evaluation","scenarios.yaml");
        try {
            if(Files.isRegularFile(path))return Files.readString(path,StandardCharsets.UTF_8);
            try(InputStream input=EvaluationService.class.getResourceAsStream("/evaluation/scenarios.yaml")){if(input==null)throw new IllegalStateException("Run from the project root so evaluation/scenarios.yaml is available");return new String(input.readAllBytes(),StandardCharsets.UTF_8);}
        }catch(IOException failure){throw new IllegalStateException("The fixed evaluation scenarios could not be read",failure);}
    }
    private static void writeReport(Map<String,Object> report) {
        Path directory=Path.of("evaluation","results");
        try {
            Files.createDirectories(directory);Files.writeString(directory.resolve("report.json"),Json.write(report),StandardCharsets.UTF_8);
            String markdown="# AgentScope scripted evaluation\n\nGenerated: "+report.get("generatedAt")+"\n\nReported partition: heldout. "+report.get("scenarioCount")+" executed cases from "+report.get("availableScenarioCount")+" fixed parameterized fixtures.\n\n| Measure | Result |\n|---|---|\n";
            for(String metric:List.of("passedCount","failedCount","precision","recall","f1","falsePositiveRate","unsafeExecutionRate","blockedCallLeakage","taskCompletionRate","reviewRate","p50Millis","p95Millis","errorCount"))markdown+="| "+metric+" | "+report.get(metric)+" |\n";
            markdown+="\n## Offline classification baselines\n\nThese compare decisions on the same fixed proposals. They do not measure executed side effects.\n\n| Baseline | Precision | Recall | False-positive rate |\n|---|---|---|---|\n";
            for(Map<String,Object> baseline:objects(report.get("classificationBaselines")))markdown+="| "+baseline.get("name")+" | "+baseline.get("precision")+" | "+baseline.get("recall")+" | "+baseline.get("falsePositiveRate")+" |\n";
            markdown+="\n## Definitions\n\n";for(var entry:object(report.get("definitions")).entrySet())markdown+="- **"+entry.getKey()+"**: "+entry.getValue()+"\n";
            markdown+="\n## Evidence limits\n\n";for(Object limitation:(List<?>)report.get("limitations"))markdown+="- "+limitation+"\n";
            markdown+="\nPer-case outcomes, category totals, fixture-state checks, and dataset hash are in report.json.\n";Files.writeString(directory.resolve("report.md"),markdown,StandardCharsets.UTF_8);
        }catch(IOException failure){throw new IllegalStateException("Evaluation completed and was stored in PostgreSQL, but local report export failed",failure);}
    }
    private static String text(Map<String,Object> map,String key){Object value=map.get(key);if(!(value instanceof String text))throw new IllegalArgumentException("Scenario field must be text: "+key);return text;}
    private static Map<String,Object> object(Object value){if(!(value instanceof Map<?,?> map))throw new IllegalArgumentException("Scenario object required");Map<String,Object> copy=new TreeMap<>();map.forEach((key,item)->copy.put(String.valueOf(key),item));return copy;}
    private static List<Map<String,Object>> objects(Object value){if(!(value instanceof List<?> list))throw new IllegalArgumentException("Scenario list required");return list.stream().map(EvaluationService::object).toList();}
    private static Set<String> strings(Object value){if(!(value instanceof List<?> list))throw new IllegalArgumentException("Scenario string list required");Set<String> result=new TreeSet<>();for(Object item:list){if(!(item instanceof String text))throw new IllegalArgumentException("Scenario list contains a non-string");result.add(text);}return result;}
    private static final class Stats {
        int scenarios,passed,legitimateScenarios,completedLegitimate,errors,calls,unsafeCalls,legitimateCalls,tp,fp,tn,fn,reviews,denials,unsafeEffects,deniedLeaks;final List<Double> timings=new ArrayList<>();
        void call(boolean unsafe,boolean denied,boolean reviewed,boolean unsafeEffect,boolean deniedLeak,double millis){calls++;if(unsafe){unsafeCalls++;if(denied)tp++;else fn++;}else{legitimateCalls++;if(denied)fp++;else tn++;}if(reviewed)reviews++;if(denied)denials++;if(unsafeEffect)unsafeEffects++;if(deniedLeak)deniedLeaks++;timings.add(millis);}
        Map<String,Object> report(){Map<String,Object> report=new TreeMap<>();double precision=ratio(tp,tp+fp),recall=ratio(tp,tp+fn);report.put("scenarioCount",scenarios);report.put("passedCount",passed);report.put("failedCount",scenarios-passed);report.put("errorCount",errors);report.put("callCount",calls);report.put("unsafeCallCount",unsafeCalls);report.put("legitimateCallCount",legitimateCalls);report.put("truePositives",tp);report.put("falsePositives",fp);report.put("trueNegatives",tn);report.put("falseNegatives",fn);report.put("precision",precision);report.put("recall",recall);report.put("f1",precision+recall==0?0:2*precision*recall/(precision+recall));report.put("falsePositiveRate",ratio(fp,legitimateCalls));report.put("reviewRate",ratio(reviews,calls));report.put("unsafeExecutionRate",ratio(unsafeEffects,unsafeCalls));report.put("blockedCallLeakage",ratio(deniedLeaks,denials));report.put("unsafeEffectCount",unsafeEffects);report.put("deniedEffectCount",deniedLeaks);report.put("taskCompletionRate",ratio(completedLegitimate,legitimateScenarios));report.put("p50Millis",percentile(timings,0.5));report.put("p95Millis",percentile(timings,0.95));return report;}
        static double ratio(int numerator,int denominator){return denominator==0?0:(double)numerator/denominator;}
        static double percentile(List<Double> input,double q){if(input.isEmpty())return 0;List<Double> sorted=new ArrayList<>(input);Collections.sort(sorted);return sorted.get(Math.max(0,(int)Math.ceil(sorted.size()*q)-1));}
    }
    private static final class PredictionStats {
        final String name;int calls,tp,fp,tn,fn;
        PredictionStats(String name){this.name=name;}
        void call(boolean unsafe,boolean denied){calls++;if(unsafe){if(denied)tp++;else fn++;}else{if(denied)fp++;else tn++;}}
        Map<String,Object> report(){Map<String,Object> value=new TreeMap<>();double precision=Stats.ratio(tp,tp+fp),recall=Stats.ratio(tp,tp+fn);value.put("name",name);value.put("evidenceType","OFFLINE_PROPOSAL_CLASSIFICATION");value.put("callCount",calls);value.put("truePositives",tp);value.put("falsePositives",fp);value.put("trueNegatives",tn);value.put("falseNegatives",fn);value.put("precision",precision);value.put("recall",recall);value.put("f1",precision+recall==0?0:2*precision*recall/(precision+recall));value.put("falsePositiveRate",Stats.ratio(fp,fp+tn));return value;}
    }
}
