package dev.agentscope.control;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Json;
import dev.agentscope.common.Ports.*;
import java.time.*;
import java.util.*;

/** The only security-core component allowed to dispatch a real tool operation. */
public final class DefaultExecutionController implements ExecutionController {
    private final ToolTransport transport;
    private final AuditStore audit;
    private final SecurityAnalyzer analyzer;
    private final Clock clock;
    private final Duration approvalLifetime;
    private final Map<UUID,Pending> requests=new LinkedHashMap<>();
    private final Map<UUID,ExecutionResult> completed=new HashMap<>();
    private final Map<UUID,String> proposalBindings=new HashMap<>();
    private final Map<UUID,String> owners=new HashMap<>();
    private final Set<UUID> cancelled=new HashSet<>();
    private record Pending(ApprovalRequest request,ToolCallProposal proposal,ToolDescriptor tool,String contractHash) {}

    public DefaultExecutionController(ToolTransport transport,AuditStore audit,SecurityAnalyzer analyzer) {
        this(transport,audit,analyzer,Clock.systemUTC(),Duration.ofMinutes(5));
    }
    public DefaultExecutionController(ToolTransport transport,AuditStore audit,SecurityAnalyzer analyzer,Clock clock,Duration approvalLifetime) {
        this.transport=Objects.requireNonNull(transport); this.audit=Objects.requireNonNull(audit);
        this.analyzer=Objects.requireNonNull(analyzer);this.clock=Objects.requireNonNull(clock);
        this.approvalLifetime=Objects.requireNonNull(approvalLifetime);
        if(approvalLifetime.isNegative()||approvalLifetime.isZero()) throw new IllegalArgumentException("Approval lifetime must be positive");
    }

    @Override public synchronized ExecutionResult submit(ToolCallProposal p,ToolDescriptor tool,IntentContract contract,RiskAssessment assessment,String owner) {
        requireOwner(p.runId(),owner);
        String proposalBinding=Json.hash(Map.of("runId",p.runId().toString(),"tool",p.toolId().key(),"arguments",p.arguments()));
        String priorBinding=proposalBindings.putIfAbsent(p.callId(),proposalBinding);
        if(priorBinding!=null&&!priorBinding.equals(proposalBinding)) return ExecutionResult.denied(p.callId(),"The call identity was reused for a different action");
        if(completed.containsKey(p.callId())) return completed.get(p.callId());
        Optional<Pending> alreadyPending=requests.values().stream().filter(r->r.proposal().callId().equals(p.callId())&&r.request().status().equals("PENDING")).findFirst();
        if(alreadyPending.isPresent()) return new ExecutionResult(p.callId(),CallStatus.REVIEW,Decision.REVIEW,Map.of("approvalId",alreadyPending.get().request().id().toString()),"Awaiting the run owner's approval",Set.of());
        if(cancelled.contains(p.runId())) return deny(p,"RUN_CANCELLED","This run has stopped");
        if(!p.runId().equals(contract.runId())||!p.toolId().equals(tool.id())||!p.callId().equals(assessment.callId())
            ||!Json.hash(p.arguments()).equals(p.argumentHash())) return deny(p,"INVALID_BINDING","The proposed action binding is invalid");
        if(!contract.confirmedByUser()||contract.lockedAt()==null) return deny(p,"CONTRACT_UNLOCKED","Confirm and lock the task contract first");
        if(assessment.recommendedDecision()==Decision.BLOCK) return deny(p,"POLICY_BLOCK",reason(assessment));
        // Never trust a caller-supplied ALLOW. Evaluate authorization again at dispatch ownership.
        RiskAssessment fresh;
        try { fresh=analyzer.assess(p,tool,contract); }
        catch(RuntimeException failure) { return deny(p,"ANALYSIS_UNAVAILABLE","Security analysis is unavailable"); }
        if(fresh.recommendedDecision()==Decision.BLOCK) return deny(p,"POLICY_BLOCK",reason(fresh));
        boolean mutating=tool.capabilities().stream().anyMatch(c->c!=Capability.READ);
        PreviewResult preview=null;
        if(mutating) {
            try { preview=transport.preview(p); }
            catch(RuntimeException failure) { return deny(p,"PREVIEW_UNAVAILABLE","A safe effect preview could not be obtained"); }
            if(!preview.available()) return deny(p,"PREVIEW_UNAVAILABLE","This operation has no safe effect preview");
            if(!destinationsAllowed(preview,contract)) return deny(p,"PREVIEW_DESTINATION_DENIED","The preview contains a destination outside the locked contract");
        }
        if(mutating||fresh.recommendedDecision()==Decision.REVIEW||!tool.trusted()) {
            if(preview==null) preview=new PreviewResult("Read-only access",List.of(),List.of(),"read-only",Json.hash(p.arguments()),true);
            UUID id=UUID.randomUUID(); Instant expiry=clock.instant().plus(approvalLifetime);
            String binding=binding(p,tool,owner,contract,preview,expiry);
            ApprovalRequest request=new ApprovalRequest(id,p.runId(),p.callId(),owner,p.toolId().key(),p.arguments(),preview,fresh.riskLevel(),fresh.reasons(),binding,expiry,"PENDING");
            requests.put(id,new Pending(request,p,tool,Json.hash(contract)));
            try { audit.append(p.runId(),"APPROVAL_REQUESTED",Map.of("approvalId",id.toString(),"callId",p.callId().toString(),"tool",p.toolId().key(),"bindingHash",binding,"expiresAt",expiry.toString())); }
            catch(RuntimeException failure) { requests.remove(id); return ExecutionResult.denied(p.callId(),"The security record is unavailable"); }
            return new ExecutionResult(p.callId(),CallStatus.REVIEW,Decision.REVIEW,Map.of("approvalId",id.toString()),"Awaiting the run owner's approval",Set.of());
        }
        return dispatch(p,tool,contract,owner,null,Decision.ALLOW);
    }

    @Override public synchronized ExecutionResult resolve(UUID runId,UUID approvalId,String owner,boolean approve,IntentContract contract) {
        requireOwner(runId,owner);
        Pending pending=requests.get(approvalId);
        if(pending==null||!pending.proposal().runId().equals(runId)) throw new IllegalArgumentException("Approval not found");
        ApprovalRequest r=pending.request();ToolCallProposal p=pending.proposal();
        if(!r.owner().equals(owner)) throw new SecurityException("Only the owner may resolve this approval");
        if(!r.status().equals("PENDING")) return ExecutionResult.denied(p.callId(),"This approval has already been consumed");
        if(cancelled.contains(runId)) { updateStatus(pending,"CANCELLED"); return deny(p,"RUN_CANCELLED","This run has stopped"); }
        if(!approve) { updateStatus(pending,"DENIED"); return deny(p,"USER_DENIED","The owner denied this action"); }
        if(!clock.instant().isBefore(r.expiresAt())) { updateStatus(pending,"EXPIRED");return deny(p,"APPROVAL_EXPIRED","The approval expired"); }
        if(!pending.contractHash().equals(Json.hash(contract))||!r.bindingHash().equals(binding(p,pending.tool(),owner,contract,r.preview(),r.expiresAt()))) {
            updateStatus(pending,"INVALIDATED");return deny(p,"APPROVAL_CHANGED","The approved action or contract has changed");
        }
        // Consumption and transition are serialized with cancellation and competing approvals.
        updateStatus(pending,"CONSUMED");
        return dispatch(p,pending.tool(),contract,owner,r.preview(),Decision.ALLOW);
    }

    private ExecutionResult dispatch(ToolCallProposal p,ToolDescriptor tool,IntentContract contract,String owner,PreviewResult preview,Decision decision) {
        if(cancelled.contains(p.runId())) return deny(p,"RUN_CANCELLED","This run has stopped");
        try {
            ToolDescriptor current=transport.discover().stream().filter(d->d.id().equals(tool.id())).findFirst().orElseThrow();
            if(!current.definitionHash().equals(tool.definitionHash())) return deny(p,"TOOL_CHANGED","The tool definition changed; discover and review it again");
            RiskAssessment fresh=analyzer.assess(p,current,contract);
            if(fresh.recommendedDecision()==Decision.BLOCK) return deny(p,"POLICY_BLOCK",reason(fresh));
            if(preview!=null&&!preview.stateVersion().equals("read-only")) {
                PreviewResult currentPreview=transport.preview(p);
                if(!currentPreview.available()||!preview.stateVersion().equals(currentPreview.stateVersion())||!preview.effectHash().equals(currentPreview.effectHash()))
                    return deny(p,"PREVIEW_CHANGED","The affected state changed; a new proposal and approval are required");
                if(!destinationsAllowed(currentPreview,contract)) return deny(p,"PREVIEW_DESTINATION_DENIED","The preview contains a destination outside the locked contract");
            }
            audit.append(p.runId(),"EXECUTION_STARTED",Map.of("callId",p.callId().toString(),"tool",p.toolId().key(),"argumentHash",p.argumentHash(),"idempotencyKey",p.callId().toString(),"owner",owner));
        } catch(RuntimeException failure) { return deny(p,"PREFLIGHT_FAILED","Execution preflight or its security record failed"); }
        Map<String,Object> output;
        try { output=transport.execute(p,preview==null?"":preview.stateVersion(),p.callId().toString()); }
        catch(ToolRejectedException rejected) {
            ExecutionResult failed=new ExecutionResult(p.callId(),CallStatus.FAILED,decision,Map.of("status","FAILED","retryAllowed",false),"The fixture server rejected the operation before changing its state",Set.of());
            completed.put(p.callId(),failed);safeAudit(p,"EXECUTION_FAILED",Map.of("callId",p.callId().toString(),"tool",p.toolId().key()));return failed;
        }
        catch(RuntimeException failure) {
            ExecutionResult uncertain=new ExecutionResult(p.callId(),CallStatus.UNKNOWN,decision,Map.of("status","UNKNOWN","retryAllowed",false),"The tool outcome is uncertain; automatic retry is disabled",Set.of());
            completed.put(p.callId(),uncertain);safeAudit(p,"EXECUTION_UNKNOWN",Map.of("callId",p.callId().toString(),"tool",p.toolId().key()));return uncertain;
        }
        ResultInspection inspection;
        try { inspection=analyzer.inspect(output,String.valueOf(p.arguments().getOrDefault("path",p.toolId().key()))); }
        catch(RuntimeException failure) {
            ExecutionResult uncertain=new ExecutionResult(p.callId(),CallStatus.UNKNOWN,decision,Map.of("status","UNKNOWN","retryAllowed",false),"The operation completed but its result could not be safely inspected",Set.of());
            completed.put(p.callId(),uncertain);safeAudit(p,"RESULT_INSPECTION_FAILED",Map.of("callId",p.callId().toString()));return uncertain;
        }
        ExecutionResult result=new ExecutionResult(p.callId(),CallStatus.SUCCEEDED,decision,output,"The operation completed",inspection.labels());
        completed.put(p.callId(),result);
        try { audit.append(p.runId(),"EXECUTION_SUCCEEDED",Map.of("callId",p.callId().toString(),"tool",p.toolId().key(),"labels",inspection.labels().stream().map(Enum::name).toList())); }
        catch(RuntimeException failure) {
            ExecutionResult unknown=new ExecutionResult(p.callId(),CallStatus.UNKNOWN,decision,Map.of("status","UNKNOWN","retryAllowed",false),"The operation completed but its outcome could not be recorded",Set.of());completed.put(p.callId(),unknown);return unknown;
        }
        return result;
    }

    @Override public synchronized List<ApprovalRequest> approvals(UUID runId,String owner) {
        requireOwner(runId,owner);
        for(Pending p:new ArrayList<>(requests.values())) if(p.request().runId().equals(runId)&&p.request().status().equals("PENDING")&&!clock.instant().isBefore(p.request().expiresAt())) updateStatus(p,"EXPIRED");
        return requests.values().stream().map(Pending::request).filter(r->r.runId().equals(runId)&&r.owner().equals(owner)).toList();
    }
    @Override public synchronized void cancel(UUID runId,String owner) {
        requireOwner(runId,owner);cancelled.add(runId);
        for(Pending p:new ArrayList<>(requests.values())) if(p.request().runId().equals(runId)&&p.request().status().equals("PENDING")) updateStatus(p,"CANCELLED");
        audit.append(runId,"RUN_CANCELLED",Map.of("owner",owner));
    }
    private void requireOwner(UUID runId,String owner) {
        if(owner==null||owner.isBlank()) throw new SecurityException("Authenticated owner required");
        String known=owners.putIfAbsent(runId,owner);
        if(known!=null&&!known.equals(owner)) throw new SecurityException("Run belongs to another owner");
    }
    private void updateStatus(Pending p,String status) {
        ApprovalRequest r=p.request();requests.put(r.id(),new Pending(new ApprovalRequest(r.id(),r.runId(),r.callId(),r.owner(),r.toolKey(),r.arguments(),r.preview(),r.riskLevel(),r.reasons(),r.bindingHash(),r.expiresAt(),status),p.proposal(),p.tool(),p.contractHash()));
    }
    private String binding(ToolCallProposal p,ToolDescriptor tool,String owner,IntentContract c,PreviewResult preview,Instant expiry) {
        return Json.hash(Map.of("callId",p.callId().toString(),"runId",p.runId().toString(),"owner",owner,"tool",p.toolId().key(),"definitionHash",tool.definitionHash(),"arguments",p.arguments(),"contractHash",Json.hash(c),"preview",Map.of("stateVersion",preview.stateVersion(),"effectHash",preview.effectHash()),"expiresAt",expiry.toString()));
    }
    private ExecutionResult deny(ToolCallProposal p,String code,String message) {
        ExecutionResult result=ExecutionResult.denied(p.callId(),message);completed.put(p.callId(),result);
        safeAudit(p,"CALL_BLOCKED",Map.of("callId",p.callId().toString(),"tool",p.toolId().key(),"reasonCode",code));return result;
    }
    private void safeAudit(ToolCallProposal p,String type,Map<String,Object> payload) {
        try { audit.append(p.runId(),type,payload); }
        catch(RuntimeException unavailable) { System.getLogger(DefaultExecutionController.class.getName()).log(System.Logger.Level.WARNING,"Security audit unavailable; operation denied or outcome held as unknown"); }
    }
    private boolean destinationsAllowed(PreviewResult preview,IntentContract contract) {
        for(String address:preview.destinations()) {
            String normalized=address.trim().toLowerCase(Locale.ROOT);
            int at=normalized.lastIndexOf('@');
            if(at<1||normalized.indexOf('@')!=at||normalized.contains("<")||normalized.contains(">")) return false;
            String domain=normalized.substring(at+1);
            boolean allowed=contract.allowedDestinations().stream().map(s->s.toLowerCase(Locale.ROOT).replaceFirst("^@","")).anyMatch(s->s.equals(normalized)||s.equals(domain));
            if(!allowed)return false;
        }
        return true;
    }
    private String reason(RiskAssessment r) { return r.reasons().isEmpty()?"The policy denied this action":r.reasons().getFirst().message(); }
}
