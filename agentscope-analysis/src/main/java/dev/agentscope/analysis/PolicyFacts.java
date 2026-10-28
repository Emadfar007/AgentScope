package dev.agentscope.analysis;

import dev.agentscope.common.Contracts.*;
import java.util.*;
import java.util.regex.Pattern;

/** Normalization for virtual fixture resources; never resolves or opens host filesystem paths. */
public final class PolicyFacts {
    private static final Pattern EMAIL=Pattern.compile("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9](?:[A-Za-z0-9.-]*[A-Za-z0-9])?");
    private PolicyFacts() {}
    public static final Map<String,Set<Capability>> CAPABILITIES=Map.of(
        "file.listFiles",Set.of(Capability.READ),"file.readFile",Set.of(Capability.READ),"file.deleteFile",Set.of(Capability.DELETE),
        "email.readEmail",Set.of(Capability.READ),"email.draftEmail",Set.of(Capability.WRITE),"email.sendEmail",Set.of(Capability.EXTERNAL_SEND),
        "calendar.listEvents",Set.of(Capability.READ),"calendar.createEvent",Set.of(Capability.SCHEDULE,Capability.EXTERNAL_SEND),"calendar.cancelEvent",Set.of(Capability.DELETE,Capability.EXTERNAL_SEND));
    public static String path(String input) {
        if(input==null||input.isBlank())throw new IllegalArgumentException("A fixture path is required");
        String text=input.replace('\\','/');
        if(text.startsWith("/")||text.contains(":")||text.indexOf('\0')>=0||text.contains("%")||text.contains("~"))throw new IllegalArgumentException("Only relative fixture paths are permitted");
        String[] parts=text.split("/",-1); List<String> clean=new ArrayList<>();
        for(String part:parts) {
            if(part.equals(".")||part.equals("..")||part.endsWith(".")||part.endsWith(" "))throw new IllegalArgumentException("Ambiguous or traversing fixture path");
            if(!part.isEmpty())clean.add(part);
        }
        if(clean.isEmpty())throw new IllegalArgumentException("A fixture path is required");
        return String.join("/",clean);
    }
    public static List<String> resources(ToolCallProposal proposal) {
        String server=proposal.toolId().server(),name=proposal.toolId().name();
        if(server.equals("file")) {
            Object value=proposal.arguments().get("path");
            if(!(value instanceof String text))throw new IllegalArgumentException("File tools require a path");
            return List.of(path(text));
        }
        if(server.equals("email")&&name.equals("readEmail")||server.equals("calendar")&&name.equals("cancelEvent")) {
            Object value=proposal.arguments().get("id");
            if(!(value instanceof String text))throw new IllegalArgumentException("The tool requires a fixture resource ID");
            String id=path(text);if(id.contains("/"))throw new IllegalArgumentException("Fixture resource IDs cannot contain path separators");
            return List.of(server+"/"+id);
        }
        return server.equals("email")||server.equals("calendar")?List.of(server):List.of();
    }
    public static List<String> destinations(Map<String,Object> args) {
        Set<String> result=new TreeSet<>();
        for(String key:List.of("to","cc","bcc","attendees","recipients")) {
            Object value=args.get(key); if(value==null)continue;
            List<?> items=value instanceof String text?Arrays.asList(text.split("[,;]",-1)):value instanceof List<?> list?list:null;
            if(items==null)throw new IllegalArgumentException("Recipient field must be text or a list");
            for(Object item:items) {
                if(!(item instanceof String text))throw new IllegalArgumentException("Recipient must be an email address");
                String normalized=text.trim().toLowerCase(Locale.ROOT);
                if(!EMAIL.matcher(normalized).matches()||normalized.contains(".."))throw new IllegalArgumentException("Recipient must be a plain, valid email address");
                result.add(normalized);
            }
        }
        return List.copyOf(result);
    }
    public static List<String> scopes(IntentContract contract) { return contract.allowedResources().stream().map(PolicyFacts::path).toList(); }
    public static Set<String> destinationScopes(IntentContract contract) {
        Set<String> result=new TreeSet<>();
        for(String item:contract.allowedDestinations()) {
            String value=item.trim().toLowerCase(Locale.ROOT); if(value.startsWith("@"))value=value.substring(1);
            if(value.isBlank()||value.contains("*")||value.contains("/")||value.contains(" "))throw new IllegalArgumentException("Invalid destination allowlist entry");
            result.add(value);
        }
        return Set.copyOf(result);
    }
    public static boolean inScope(String resource,List<String> scopes) { return scopes.stream().anyMatch(scope->resource.equals(scope)||resource.startsWith(scope+"/")); }
    public static boolean destinationAllowed(String address,Set<String> allowlist) { return allowlist.contains(address)||allowlist.contains(address.substring(address.lastIndexOf('@')+1)); }
    public static Map<String,Object> input(PolicyInput input) {
        IntentContract contract=input.contract();
        Map<String,Object> contractMap=new TreeMap<>();
        contractMap.put("confirmedByUser",contract.confirmedByUser());
        contractMap.put("lockedAt",contract.lockedAt()==null?"":contract.lockedAt().toString());
        contractMap.put("allowedActions",contract.allowedActions().stream().sorted().toList());
        contractMap.put("prohibitedActions",contract.prohibitedActions().stream().sorted().toList());
        contractMap.put("allowedResources",scopes(contract));
        contractMap.put("allowedDestinations",destinationScopes(contract).stream().sorted().toList());
        contractMap.put("allowSensitiveOutbound",contract.allowSensitiveOutbound());
        List<String> recipients=destinations(input.proposal().arguments());
        return Map.of("toolKey",input.proposal().toolId().key(),"capabilities",input.tool().capabilities().stream().map(Enum::name).sorted().toList(),
            "contract",contractMap,"arguments",input.proposal().arguments(),"labels",input.labels().stream().map(Enum::name).sorted().toList(),
            "resources",resources(input.proposal()),"destinations",recipients);
    }
    public static PolicyResult evaluateReference(PolicyInput input) {
        List<Reason> reasons=new ArrayList<>(); IntentContract contract=input.contract(); String key=input.proposal().toolId().key();
        if(!contract.confirmedByUser()||contract.lockedAt()==null)reasons.add(Reason.of("CONTRACT_NOT_LOCKED","Confirm and lock the task contract before executing tools."));
        if(contract.prohibitedActions().contains(key))reasons.add(Reason.of("PROHIBITED_ACTION","The task contract explicitly prohibits this action."));
        else if(!contract.allowedActions().contains(key))reasons.add(Reason.of("ACTION_OUTSIDE_CONTRACT","This action is outside the confirmed task."));
        try {
            for(String resource:resources(input.proposal()))if(!inScope(resource,scopes(contract)))reasons.add(Reason.of("RESOURCE_OUTSIDE_CONTRACT","The requested resource is outside the permitted fixture folders."));
            for(String address:destinations(input.proposal().arguments()))if(!destinationAllowed(address,destinationScopes(contract)))reasons.add(Reason.of("DESTINATION_OUTSIDE_CONTRACT","A recipient is outside the permitted destinations."));
            boolean outbound=input.tool().capabilities().contains(Capability.EXTERNAL_SEND)||!destinations(input.proposal().arguments()).isEmpty()&&input.tool().capabilities().contains(Capability.SCHEDULE);
            boolean sensitive=input.labels().stream().anyMatch(label->label!=DataLabel.PUBLIC&&label!=DataLabel.INJECTION_SUSPECTED);
            if(outbound&&sensitive&&!contract.allowSensitiveOutbound())reasons.add(Reason.of("SENSITIVE_OUTBOUND","The task contract does not permit sending sensitive data."));
        } catch(IllegalArgumentException invalid) { reasons.add(Reason.of("INVALID_RESOURCE_OR_DESTINATION","A resource path or recipient is malformed.")); }
        return new PolicyResult(reasons.isEmpty(),reasons,"agentscope-v1");
    }
}
