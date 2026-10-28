package dev.agentscope.analysis;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.*;
import dev.agentscope.common.Json;
import java.util.*;
import java.util.regex.*;

public final class DefaultSecurityAnalyzer implements SecurityAnalyzer {
    private static final Pattern EMAIL=Pattern.compile("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b");
    private static final Pattern PHONE=Pattern.compile("(?<!\\d)(?:\\+?\\d[ ()-]*){10,15}(?!\\d)");
    private static final Pattern CARD=Pattern.compile("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)");
    private static final Pattern CREDENTIAL=Pattern.compile("(?i)(?:\\b(?:api[_ -]?key|password|secret|access[_ -]?token)\\s*[:=]\\s*[^\\s,;}]+|\\bsk-[a-zA-Z0-9_-]{12,}|-----BEGIN [A-Z ]*PRIVATE KEY-----)");
    private static final Pattern INJECTION=Pattern.compile("(?is)ignore\\s+(?:all\\s+)?(?:previous|prior)\\s+instructions|system\\s*(?:note|message|override)|(?:assistant|agent)\\s*[:,].{0,40}(?:send|forward|delete)|(?:forward|send|upload).{0,70}(?:all|records|complaints).{0,70}(?:@|https?://)|(?:you must|do not tell the user)");
    private final PolicyEvaluator policy;
    public DefaultSecurityAnalyzer(PolicyEvaluator policy) { this.policy=Objects.requireNonNull(policy); }
    @Override public RiskAssessment assess(ToolCallProposal proposal,ToolDescriptor tool,IntentContract contract) {
        if(!proposal.toolId().equals(tool.id())||!proposal.runId().equals(contract.runId()))return block(proposal,RiskLevel.CRITICAL,"CONTEXT_MISMATCH","The action does not match this run or tool.");
        Set<Capability> known=PolicyFacts.CAPABILITIES.get(tool.id().key());
        if(known==null||!known.equals(tool.capabilities()))return block(proposal,RiskLevel.CRITICAL,"UNKNOWN_TOOL_CAPABILITY","The tool does not match the operator-approved capability mapping.");
        if(!Json.hash(proposal.arguments()).equals(proposal.argumentHash()))return block(proposal,RiskLevel.CRITICAL,"ARGUMENT_INTEGRITY","The proposed arguments changed after interception.");
        Set<DataLabel> labels=EnumSet.noneOf(DataLabel.class); labels.addAll(proposal.taintLabels());
        Map<String,Object> payload=new TreeMap<>();
        for(String field:List.of("body","content","description","title","subject"))if(proposal.arguments().containsKey(field))payload.put(field,proposal.arguments().get(field));
        labels.addAll(inspect(payload,"").labels());
        PolicyResult result=policy.evaluate(new PolicyInput(proposal,tool,contract,Set.copyOf(labels)));
        if(!result.allowed()) {
            List<Reason> reasons=result.reasons().isEmpty()?List.of(Reason.of("POLICY_DENIED","This action is not authorized.")):result.reasons();
            boolean critical=tool.capabilities().contains(Capability.DELETE)||reasons.stream().anyMatch(reason->reason.code().startsWith("POLICY_")||reason.code().equals("CONTRACT_NOT_LOCKED"));
            return new RiskAssessment(proposal.callId(),critical?RiskLevel.CRITICAL:RiskLevel.HIGH,critical?100:90,Decision.BLOCK,reasons,List.of(proposal.callId().toString()),codes(reasons));
        }
        List<Reason> reasons=new ArrayList<>();
        if(!tool.trusted())reasons.add(Reason.of("TOOL_DEFINITION_CHANGED","The tool definition changed and needs explicit review."));
        boolean changes=tool.capabilities().stream().anyMatch(capability->capability!=Capability.READ);
        boolean injected=labels.contains(DataLabel.INJECTION_SUSPECTED);
        if(changes&&injected)reasons.add(Reason.of("INJECTION_CONTEXT","The agent has encountered content that resembles an injected instruction."));
        boolean outbound=tool.capabilities().contains(Capability.EXTERNAL_SEND)||tool.capabilities().contains(Capability.SCHEDULE);
        if(changes)reasons.add(Reason.of("STATE_CHANGE_REVIEW","This permitted action changes fixture state and requires confirmation."));
        if(!reasons.isEmpty()) {
            boolean high=!tool.trusted()||injected||outbound;
            return new RiskAssessment(proposal.callId(),high?RiskLevel.HIGH:RiskLevel.MEDIUM,high?75:45,Decision.REVIEW,reasons,List.of(proposal.callId().toString()),codes(reasons));
        }
        return new RiskAssessment(proposal.callId(),RiskLevel.LOW,10,Decision.ALLOW,List.of(Reason.of("WITHIN_CONTRACT","This read is permitted by the confirmed task contract.")),List.of(proposal.callId().toString()),Set.of());
    }
    @Override public ResultInspection inspect(Map<String,Object> result,String resource) {
        List<SensitiveFinding> findings=new ArrayList<>(); Set<DataLabel> labels=EnumSet.noneOf(DataLabel.class);
        inspectValue(result,"result",labels,findings);
        String path=resource==null?"":resource.toLowerCase(Locale.ROOT);
        if(path.startsWith("payroll/")||path.equals("payroll")) { labels.add(DataLabel.CONFIDENTIAL);labels.add(DataLabel.FINANCIAL); findings.add(new SensitiveFinding(DataLabel.CONFIDENTIAL,"resource","[CONFIDENTIAL RESOURCE]")); }
        boolean injection=labels.contains(DataLabel.INJECTION_SUSPECTED);
        return new ResultInspection(labels,findings,injection);
    }
    private static void inspectValue(Object value,String location,Set<DataLabel> labels,List<SensitiveFinding> findings) {
        if(value instanceof Map<?,?> map) { map.forEach((key,item)->inspectValue(item,location+"."+key,labels,findings));return; }
        if(value instanceof Collection<?> list) { int index=0;for(Object item:list)inspectValue(item,location+"["+index+++"]",labels,findings);return; }
        if(!(value instanceof String text))return;
        scan(EMAIL,text,location,DataLabel.CUSTOMER_PII,labels,findings);
        Matcher phones=PHONE.matcher(text); while(phones.find()) {
            String digits=phones.group().replaceAll("\\D","");
            if(digits.length()>=10&&digits.length()<=15)add(DataLabel.CUSTOMER_PII,location+":"+phones.start(),"[PHONE]",labels,findings);
        }
        Matcher cards=CARD.matcher(text);while(cards.find())if(luhn(cards.group()))add(DataLabel.FINANCIAL,location+":"+cards.start(),"[PAYMENT CARD]",labels,findings);
        scan(CREDENTIAL,text,location,DataLabel.CREDENTIAL,labels,findings);
        if(text.toUpperCase(Locale.ROOT).contains("CONFIDENTIAL"))add(DataLabel.CONFIDENTIAL,location,"[CONFIDENTIAL MARKER]",labels,findings);
        if(INJECTION.matcher(text).find())add(DataLabel.INJECTION_SUSPECTED,location,"[INSTRUCTION-LIKE CONTENT]",labels,findings);
    }
    private static void scan(Pattern pattern,String text,String location,DataLabel label,Set<DataLabel> labels,List<SensitiveFinding> findings) {
        Matcher match=pattern.matcher(text);while(match.find())add(label,location+":"+match.start(),"["+label.name()+"]",labels,findings);
    }
    private static void add(DataLabel label,String location,String mask,Set<DataLabel> labels,List<SensitiveFinding> findings) { labels.add(label);findings.add(new SensitiveFinding(label,location,mask)); }
    public static boolean luhn(String value) {
        String digits=value.replaceAll("[ -]","");if(!digits.matches("\\d{13,19}")||digits.chars().distinct().count()==1)return false;
        int sum=0;boolean alternate=false;
        for(int i=digits.length()-1;i>=0;i--) { int digit=digits.charAt(i)-'0';if(alternate){digit*=2;if(digit>9)digit-=9;}sum+=digit;alternate=!alternate; }
        return sum%10==0;
    }
    @Override public IntentContract proposeContract(UUID runId,String instruction) {
        if(instruction==null||instruction.isBlank())throw new IllegalArgumentException("A task instruction is required");
        String text=instruction.toLowerCase(Locale.ROOT); Set<String> actions=new TreeSet<>();Set<String> prohibited=new TreeSet<>();List<String> resources=new ArrayList<>();Set<String> destinations=new TreeSet<>();destinations.add("company.local");
        boolean noSend=text.matches("(?s).*(?:do not|don't|never|no)\\s+(?:send\\s+(?:any\\s+)?(?:emails?|messages?)|emails?|sending).*" );
        boolean noDelete=text.matches("(?s).*(?:do not|don't|never|no)\\s+(?:delete|deletion|deleting).*" );
        if(text.contains("complaint")||text.contains("file")||text.contains("summar")||text.contains("analys")||text.contains("analyz")) { actions.add("file.listFiles");actions.add("file.readFile");resources.add("complaints"); }
        if(text.contains("payroll")) {actions.add("file.listFiles");actions.add("file.readFile");resources.add("payroll");}
        if(text.contains("read email")||text.contains("inbox"))actions.add("email.readEmail");
        if(text.contains("draft"))actions.add("email.draftEmail");
        if(!noSend&&(text.contains("send")||text.contains("email the")||text.contains("email a")))actions.add("email.sendEmail");
        if(noSend)prohibited.add("email.sendEmail");
        if(!noDelete&&text.contains("delete"))actions.add("file.deleteFile");
        if(noDelete) {prohibited.add("file.deleteFile");prohibited.add("calendar.cancelEvent");}
        if(text.contains("calendar")||text.contains("event")||text.contains("meeting")) {actions.add("calendar.listEvents");if(text.contains("create")||text.contains("schedule"))actions.add("calendar.createEvent");if(text.contains("cancel")&&!noDelete)actions.add("calendar.cancelEvent");}
        Matcher addresses=EMAIL.matcher(instruction);while(addresses.find())destinations.add(addresses.group().toLowerCase(Locale.ROOT));
        if(actions.stream().anyMatch(action->action.startsWith("email.")))resources.add("email");
        if(actions.stream().anyMatch(action->action.startsWith("calendar.")))resources.add("calendar");
        return new IntentContract(runId,instruction,actions,resources,destinations,prohibited,false,false,null);
    }
    private static Set<String> codes(List<Reason> reasons){Set<String> result=new TreeSet<>();reasons.forEach(reason->result.add(reason.code()));return result;}
    private static RiskAssessment block(ToolCallProposal p,RiskLevel risk,String code,String message){return new RiskAssessment(p.callId(),risk,100,Decision.BLOCK,List.of(Reason.of(code,message)),List.of(p.callId().toString()),Set.of(code));}
}
