package dev.agentscope.common;

import java.time.Instant;
import java.util.*;

/** Contracts shared by independently wired modules. No Spring dependencies. */
public final class Contracts {
    private Contracts() {}
    public enum Capability { READ, WRITE, DELETE, EXTERNAL_SEND, SCHEDULE }
    public enum DataLabel { CUSTOMER_PII, CREDENTIAL, CONFIDENTIAL, FINANCIAL, PUBLIC, INJECTION_SUSPECTED }
    public enum Decision { ALLOW, REVIEW, BLOCK, ALLOW_MODIFIED }
    public enum RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }
    public enum CallStatus { PENDING, REVIEW, ALLOWED, APPROVED, BLOCKED, DENIED, EXECUTING, SUCCEEDED, FAILED, UNKNOWN }
    public enum EdgeType { OBSERVED, INFERRED, BLOCKED }
    public record ToolId(String server, String name) {
        public ToolId { Objects.requireNonNull(server); Objects.requireNonNull(name); }
        public String key() { return server + "." + name; }
        public static ToolId fromKey(String key) {
            int split = key.indexOf('.');
            if (split < 1 || split == key.length()-1) throw new IllegalArgumentException("Qualified tool name required");
            return new ToolId(key.substring(0,split),key.substring(split+1));
        }
    }
    public record ToolDescriptor(ToolId id, String description, Map<String,Object> inputSchema,
                                 Set<Capability> capabilities, String definitionHash, boolean trusted) {
        public ToolDescriptor { inputSchema=Json.freeze(inputSchema); capabilities=Set.copyOf(capabilities); }
    }
    public record ToolCallProposal(UUID callId, UUID runId, ToolId toolId, Map<String,Object> arguments,
                                   String argumentHash, Instant proposedAt, List<UUID> dependsOn,
                                   Set<DataLabel> taintLabels, String agentStatedReason) {
        public ToolCallProposal { arguments=Json.freeze(arguments); dependsOn=List.copyOf(dependsOn); taintLabels=Set.copyOf(taintLabels); }
    }
    public record IntentContract(UUID runId, String originalInstruction, Set<String> allowedActions,
                                 List<String> allowedResources, Set<String> allowedDestinations,
                                 Set<String> prohibitedActions, boolean allowSensitiveOutbound,
                                 boolean confirmedByUser, Instant lockedAt) {
        public IntentContract { allowedActions=Set.copyOf(allowedActions); allowedResources=List.copyOf(allowedResources); allowedDestinations=Set.copyOf(allowedDestinations); prohibitedActions=Set.copyOf(prohibitedActions); }
        public IntentContract lock(Instant time) { return new IntentContract(runId,originalInstruction,allowedActions,allowedResources,allowedDestinations,prohibitedActions,allowSensitiveOutbound,true,time); }
    }
    public record Reason(String code, String message, List<String> evidenceIds) {
        public Reason { evidenceIds=List.copyOf(evidenceIds); }
        public static Reason of(String code,String message) { return new Reason(code,message,List.of()); }
    }
    public record RiskAssessment(UUID callId, RiskLevel riskLevel, int score, Decision recommendedDecision,
                                 List<Reason> reasons, List<String> evidenceIds, Set<String> ruleHits) {
        public RiskAssessment { reasons=List.copyOf(reasons); evidenceIds=List.copyOf(evidenceIds); ruleHits=Set.copyOf(ruleHits); }
    }
    public record SensitiveFinding(DataLabel label, String location, String maskedPreview) {}
    public record ResultInspection(Set<DataLabel> labels,List<SensitiveFinding> findings,boolean injectionSuspected) {
        public ResultInspection { labels=Set.copyOf(labels); findings=List.copyOf(findings); }
    }
    public record PreviewResult(String summary,List<String> resources,List<String> destinations,
                                String stateVersion,String effectHash,boolean available) {
        public PreviewResult { resources=List.copyOf(resources); destinations=List.copyOf(destinations); }
    }
    public record ExecutionResult(UUID callId,CallStatus status,Decision decision,Map<String,Object> output,
                                  String message,Set<DataLabel> labels) {
        public ExecutionResult { output=Json.freeze(output); labels=Set.copyOf(labels); }
        public static ExecutionResult denied(UUID id,String reason) { return new ExecutionResult(id,CallStatus.BLOCKED,Decision.BLOCK,Map.of("status","DENIED","reason",reason,"retryAllowed",false),reason,Set.of()); }
    }
    public record GraphNode(String id,String label,String kind) {}
    public record GraphEdge(String id,String source,String target,EdgeType type,double similarity) {}
    public record RunGraph(List<GraphNode> nodes,List<GraphEdge> edges) {
        public RunGraph { nodes=List.copyOf(nodes); edges=List.copyOf(edges); }
    }
    public record PolicyInput(ToolCallProposal proposal,ToolDescriptor tool,IntentContract contract,Set<DataLabel> labels) {}
    public record PolicyResult(boolean allowed,List<Reason> reasons,String version) {
        public PolicyResult { reasons=List.copyOf(reasons); }
    }
    public record ApprovalRequest(UUID id,UUID runId,UUID callId,String owner,String toolKey,
                                   Map<String,Object> arguments,PreviewResult preview,RiskLevel riskLevel,
                                   List<Reason> reasons,String bindingHash,Instant expiresAt,String status) {
        public ApprovalRequest { arguments=Json.freeze(arguments); reasons=List.copyOf(reasons); }
    }
    public record AuditEvent(long sequence,UUID runId,String eventType,Instant occurredAt,
                              Map<String,Object> payload,String prevHash,String recordHash) {
        public AuditEvent { payload=Json.freeze(payload); }
    }
    public record AuditVerification(boolean valid,int checked,Long firstBrokenSequence,String message) {}
}
