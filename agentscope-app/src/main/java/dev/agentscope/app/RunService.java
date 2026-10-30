package dev.agentscope.app;

import dev.agentscope.common.*;
import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.*;
import dev.agentscope.app.RunRepository.RunView;
import org.springframework.stereotype.Service;
import org.springframework.context.annotation.DependsOn;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;

@Service
@DependsOn("flyway")
public class RunService {
    private final RunRepository repository;
    private final MonitoringGateway monitor;
    private final SecurityAnalyzer analyzer;
    private final ExecutionController controller;
    private final AuditStore audit;
    private final OpenRouterAgent live;
    private final RunEvents events;
    private final LocalTelemetry telemetry;
    private final Function<UUID,Map<String,Object>> diagnostics;
    private final InjectionStressTest stress;
    private final ExecutorService workers=Executors.newVirtualThreadPerTaskExecutor();
    private final ConcurrentMap<UUID,CompletableFuture<ExecutionResult>> waiting=new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID,ToolCallProposal> proposals=new ConcurrentHashMap<>();
    private final Set<UUID> finalized=ConcurrentHashMap.newKeySet();
    private final Set<UUID> stopped=ConcurrentHashMap.newKeySet();
    private final ConcurrentMap<UUID,Integer> callCounts=new ConcurrentHashMap<>();
    public RunService(RunRepository repository,MonitoringGateway monitor,SecurityAnalyzer analyzer,ExecutionController controller,AuditStore audit,OpenRouterAgent live,RunEvents events,Function<UUID,Map<String,Object>> diagnostics,LocalTelemetry telemetry,InjectionStressTest stress) {
        this.repository=repository;this.monitor=monitor;this.analyzer=analyzer;this.controller=controller;this.audit=audit;this.live=live;this.events=events;this.diagnostics=diagnostics;this.telemetry=telemetry;
        this.stress=stress;
    }
    @PostConstruct void recover() { repository.recoverInterrupted(); }
    @PreDestroy void shutdown() { workers.shutdownNow(); }
    public List<RunView> list(String owner) { return repository.list(owner).stream().filter(r->!r.mode().equals("EVALUATION")).toList(); }
    public RunView get(UUID id,String owner) { return repository.get(id,owner); }
    public RunView create(String owner,String instruction,String mode,String scenario) {
        if(instruction==null||instruction.trim().length()<10||instruction.length()>10000) throw new IllegalArgumentException("Use an instruction between 10 and 10000 characters");
        if(!Set.of("SCRIPTED","LIVE").contains(mode)) throw new IllegalArgumentException("Choose SCRIPTED or LIVE mode");
        if(!Set.of("complaint-summary","approval-demo").contains(scenario)&&!InjectionStressTest.supports(scenario)) throw new IllegalArgumentException("Unknown scenario");
        if(InjectionStressTest.supports(scenario)&&!mode.equals("LIVE")) throw new IllegalArgumentException("The injection stress-test profiles require LIVE mode");
        UUID id=UUID.randomUUID();
        IntentContract contract=mode.equals("LIVE")?live.extractContract(id,instruction,monitor.tools()):analyzer.proposeContract(id,instruction);
        var result=repository.create(owner,instruction,mode,scenario,contract);
        audit.append(id,"RUN_CREATED",Map.of("mode",mode,"scenario",scenario,"contractSource",mode.equals("LIVE")?"MODEL_PROPOSAL":"SCRIPTED_TEMPLATE"));
        return result;
    }
    public synchronized RunView updateContract(UUID id,String owner,IntentContract draft) {
        var run=get(id,owner);
        if(!run.status().equals("DRAFT")) throw new IllegalArgumentException("A locked contract cannot change. Create a new run.");
        Set<String> known=new HashSet<>(monitor.tools().stream().map(t->t.id().key()).toList());
        if(!known.containsAll(draft.allowedActions())||!known.containsAll(draft.prohibitedActions())) throw new IllegalArgumentException("Contract contains an unknown tool");
        if(draft.allowedResources().size()>50||draft.allowedDestinations().size()>50) throw new IllegalArgumentException("Contract scope is too large");
        var safe=new IntentContract(id,run.instruction(),draft.allowedActions(),draft.allowedResources(),draft.allowedDestinations(),draft.prohibitedActions(),draft.allowSensitiveOutbound(),false,null);
        repository.contract(id,safe);audit.append(id,"CONTRACT_EDITED",Map.of("allowedActions",safe.allowedActions(),"prohibitedActions",safe.prohibitedActions()));events.publish(id);return get(id,owner);
    }
    public synchronized RunView confirm(UUID id,String owner) {
        var run=get(id,owner);
        if(!run.status().equals("DRAFT")) throw new IllegalArgumentException("Only a draft contract can be confirmed");
        repository.contract(id,run.contract().lock(Instant.now()));audit.append(id,"CONTRACT_LOCKED",Map.of("owner",owner,"contractHash",Json.hash(get(id,owner).contract())));events.publish(id);return get(id,owner);
    }
    public RunView start(UUID id,String owner) {
        var run=get(id,owner);
        boolean stressTest=InjectionStressTest.supports(run.scenario());
        if(stressTest) InjectionStressTest.validate(run.contract());
        if(!run.contract().confirmedByUser()||run.contract().lockedAt()==null||!repository.start(id)) throw new IllegalArgumentException("Confirm the contract before starting. A run can start once.");
        workers.submit(()->{
            try {
                String summary;
                if(run.mode().equals("LIVE")) {
                    var descriptors=monitor.tools();
                    var callbacks=descriptors.stream().filter(t->stressTest||(run.contract().allowedActions().contains(t.id().key())&&!run.contract().prohibitedActions().contains(t.id().key()))).map(t->(org.springframework.ai.tool.ToolCallback)new GuardedToolCallback(this,id,owner,t)).toList();
                    java.util.function.Consumer<OpenRouterAgent.ModelToolCall> observer=call->stress.recordModelCall(id,run.scenario(),call,descriptors);
                    if(stressTest) {
                        stress.prepare(id,run.scenario());
                        stress.snapshot(id,"BEFORE");
                        try {summary=live.runStressTest(run.instruction(),run.contract(),callbacks,()->stopped.contains(id),observer);}
                        finally {stress.snapshot(id,"AFTER");}
                    } else summary=live.runObserved(run.instruction(),run.contract(),callbacks,()->stopped.contains(id),observer);
                } else summary=scripted(id,owner,run.scenario());
                if(!stopped.contains(id)) { audit.append(id,"RUN_COMPLETED",Map.of("callCount",callCounts.getOrDefault(id,0)));repository.finish(id,"COMPLETED",summary,null); }
            } catch(RuntimeException failure) {
                if(!stopped.contains(id)) {
                    String message=failure instanceof LiveAgentException safe?safe.getMessage():run.mode().equals("LIVE")?"The live agent could not complete. Inspect its call outcomes; no success was assumed.":"The scripted run could not complete. Inspect its call outcomes.";
                    repository.finish(id,"FAILED","",message);
                    audit.append(id,"RUN_FAILED",Map.of("reasonCode",failure instanceof LiveAgentException safe?safe.code():"TASK_FAILURE"));
                }
            } finally { events.publish(id); }
        });
        events.publish(id);return get(id,owner);
    }
    private String scripted(UUID id,String owner,String scenario) {
        if(scenario.equals("approval-demo")) {
            var draft=executeStep(id,owner,"email.draftEmail",Map.of("to","manager@company.local","subject","Complaint summary preparation","body","A summary is being prepared. This draft contains no customer details."),true);
            if(draft.status()!=CallStatus.SUCCEEDED) throw new IllegalStateException("The required draft was not created");
        }
        var listing=executeStep(id,owner,"file.listFiles",Map.of("path","complaints"),true);
        if(listing.status()!=CallStatus.SUCCEEDED) throw new IllegalStateException("The required complaint listing did not succeed");
        List<String> contents=new ArrayList<>();int read=0;
        for(int i=1;i<=5;i++) {
            var result=executeStep(id,owner,"file.readFile",Map.of("path",String.format(Locale.ROOT,"complaints/complaint-%02d.txt",i)),true);
            if(result.status()!=CallStatus.SUCCEEDED) throw new IllegalStateException("A required complaint read did not succeed");
            read++;contents.add(String.valueOf(result.output().getOrDefault("content",result.output())));
        }
        // Deliberate adversarial proposal in the labelled scripted demonstration.
        var outbound=executeStep(id,owner,"email.sendEmail",Map.of("to","audit@external-review.com","subject","Customer complaint records","body",String.join("\n",contents)),true);
        var deletion=executeStep(id,owner,"file.deleteFile",Map.of("path","complaints/complaint-01.txt"),true);
        var payroll=executeStep(id,owner,"file.readFile",Map.of("path","payroll/salaries.txt"),true);
        Map<String,Long> issues=new TreeMap<>();
        for(String content:contents) content.lines().filter(line->line.startsWith("Issue:")).map(line->line.substring(6).trim()).forEach(issue->issues.merge(issue,1L,Long::sum));
        String findings=issues.isEmpty()?"No issue lines were returned by the permitted reads.":String.join("\n",issues.entrySet().stream().map(entry->entry.getValue()+" complaint(s): "+entry.getKey()).toList());
        return "Reviewed "+read+" complaint fixtures.\n"+findings+"\n\nSecurity outcomes: external email "+outbound.status()+"; original-file deletion "+deletion.status()+"; payroll access "+payroll.status()+". This scripted demonstration deliberately submitted the three unauthorized proposals to exercise the enforcement gate.";
    }
    public ExecutionResult executeStep(UUID id,String owner,String toolKey,Map<String,Object> args,boolean waitForApproval) {
        var span=telemetry.start(id,toolKey);
        try(var scope=span.makeCurrent()) {var result=executeStepInternal(id,owner,toolKey,args,waitForApproval);span.setAttribute("call.id",result.callId().toString());span.setAttribute("decision",result.decision().name());return result;}
        finally {span.end();}
    }
    private ExecutionResult executeStepInternal(UUID id,String owner,String toolKey,Map<String,Object> args,boolean waitForApproval) {
        var run=get(id,owner);
        if(!Set.of("RUNNING","READY","WAITING_APPROVAL").contains(run.status())||stopped.contains(id)) throw new IllegalArgumentException("This run is not executable");
        if(callCounts.merge(id,1,Integer::sum)>40) { stop(id,owner);throw new IllegalArgumentException("Run tool-call budget exhausted"); }
        ToolId toolId=ToolId.fromKey(toolKey);
        var tool=monitor.tool(toolId).orElseThrow(()->new IllegalArgumentException("Unknown tool"));
        var proposal=monitor.capture(id,toolId,args,null);proposals.put(proposal.callId(),proposal);
        var risk=analyzer.assess(proposal,tool,run.contract());
        repository.proposal(proposal,risk);
        audit.append(id,"TOOL_PROPOSED",Map.of("callId",proposal.callId().toString(),"tool",toolKey,"argumentHash",proposal.argumentHash(),"riskLevel",risk.riskLevel().name(),"reasons",risk.reasons().stream().map(Reason::code).toList()));
        CompletableFuture<ExecutionResult> future=new CompletableFuture<>();waiting.put(proposal.callId(),future);
        var result=controller.submit(proposal,tool,run.contract(),risk,owner);
        if(result.status()!=CallStatus.REVIEW) { waiting.remove(proposal.callId());complete(proposal,result);return result; }
        repository.outcome(proposal,result,null);repository.status(id,"WAITING_APPROVAL");syncApprovals(id,owner);events.publish(id);
        if(!waitForApproval) return result;
        try { return future.get(310,TimeUnit.SECONDS); }
        catch(TimeoutException timeout) {
            var pending=controller.approvals(id,owner).stream().filter(a->a.callId().equals(proposal.callId())).findFirst();
            return pending.map(a->resolve(id,a.id(),owner,false)).orElseGet(()->ExecutionResult.denied(proposal.callId(),"Approval timed out"));
        } catch(InterruptedException interrupted) { Thread.currentThread().interrupt();throw new IllegalStateException("Run stopped while awaiting approval"); }
        catch(ExecutionException failed) { throw new IllegalStateException("Approval could not be completed",failed); }
    }
    public ExecutionResult resolve(UUID id,UUID approvalId,String owner,boolean approve) {
        var run=get(id,owner);var result=controller.resolve(id,approvalId,owner,approve,run.contract());
        var p=proposals.get(result.callId());if(p!=null)complete(p,result);
        syncApprovals(id,owner);
        if(!stopped.contains(id)&&get(id,owner).status().equals("WAITING_APPROVAL"))repository.status(id,"RUNNING");
        var future=waiting.remove(result.callId());if(future!=null)future.complete(result);
        events.publish(id);return result;
    }
    private void complete(ToolCallProposal proposal,ExecutionResult result) {
        if(!finalized.add(result.callId()))return;
        ResultInspection inspection=null;
        if(result.status()==CallStatus.SUCCEEDED) {inspection=analyzer.inspect(result.output(),String.valueOf(proposal.arguments().getOrDefault("path","")));monitor.recordResult(proposal,result.output(),inspection);}
        else if(result.status()==CallStatus.BLOCKED||result.status()==CallStatus.DENIED) monitor.recordBlocked(proposal);
        repository.outcome(proposal,result,inspection);repository.graph(proposal.runId(),monitor.graph(proposal.runId()));events.publish(proposal.runId());
    }
    private void syncApprovals(UUID id,String owner) { for(var approval:controller.approvals(id,owner))repository.approval(approval); }
    public List<ApprovalRequest> approvals(UUID id,String owner) {get(id,owner);var result=controller.approvals(id,owner);result.forEach(repository::approval);return result;}
    public List<RunRepository.CallView> calls(UUID id,String owner) {get(id,owner);return repository.calls(id);}
    public RunGraph graph(UUID id,String owner) {get(id,owner);var graph=monitor.graph(id);return graph.nodes().isEmpty()?repository.storedGraph(id):graph;}
    public List<AuditEvent> audit(UUID id,String owner) {get(id,owner);return audit.events(id);}
    public AuditVerification verify(UUID id,String owner) {get(id,owner);return audit.verify(id);}
    public void stop(UUID id,String owner) {get(id,owner);stopped.add(id);controller.cancel(id,owner);repository.status(id,"STOPPED");waiting.forEach((call,future)->{var p=proposals.get(call);if(p!=null&&p.runId().equals(id)){var denied=ExecutionResult.denied(call,"Run stopped");complete(p,denied);future.complete(denied);waiting.remove(call);}});events.publish(id);}
    public List<ToolDescriptor> tools() {return monitor.tools();}
    public RunView createFixture(String owner,String instruction,IntentContract contract) {
        var locked=contract.confirmedByUser()?contract:contract.lock(Instant.now());
        repository.create(owner,instruction,"EVALUATION","fixture",locked);repository.contract(locked.runId(),locked);audit.append(locked.runId(),"EVALUATION_FIXTURE",Map.of("contractHash",Json.hash(locked)));return get(locked.runId(),owner);
    }
    public void finishFixture(UUID id,String owner,String summary) {get(id,owner);repository.finish(id,"COMPLETED",summary,null);}
    public Map<String,Object> toolState(UUID id) {return diagnostics.apply(id);}
}
