package dev.agentscope.common;

import dev.agentscope.common.Contracts.*;
import java.time.Instant;
import java.util.*;

public final class Ports {
    private Ports() {}
    /** A definite server rejection before any effect, distinct from an uncertain transport outcome. */
    public static final class ToolRejectedException extends RuntimeException {
        public ToolRejectedException(String message) { super(message); }
    }
    public interface MonitoringGateway {
        void register(ToolDescriptor tool);
        List<ToolDescriptor> tools();
        Optional<ToolDescriptor> tool(ToolId id);
        ToolCallProposal capture(UUID runId,ToolId tool,Map<String,Object> args,String reason);
        void recordResult(ToolCallProposal proposal,Map<String,Object> result,ResultInspection inspection);
        void recordBlocked(ToolCallProposal proposal);
        Set<DataLabel> labels(UUID runId);
        RunGraph graph(UUID runId);
        void trust(ToolId tool,String expectedDefinitionHash);
    }
    public interface SecurityAnalyzer {
        RiskAssessment assess(ToolCallProposal proposal,ToolDescriptor tool,IntentContract contract);
        ResultInspection inspect(Map<String,Object> result,String resource);
        IntentContract proposeContract(UUID runId,String instruction);
    }
    public interface PolicyEvaluator { PolicyResult evaluate(PolicyInput input); }
    /** Implementations expose real execution only to the controller. */
    public interface ToolTransport extends AutoCloseable {
        List<ToolDescriptor> discover();
        PreviewResult preview(ToolCallProposal proposal);
        Map<String,Object> execute(ToolCallProposal proposal,String expectedStateVersion,String idempotencyKey);
        default void close() {}
    }
    public interface AuditStore {
        void append(UUID runId,String type,Map<String,Object> redactedPayload);
        List<AuditEvent> events(UUID runId);
        AuditVerification verify(UUID runId);
    }
    public interface ExecutionController {
        ExecutionResult submit(ToolCallProposal proposal,ToolDescriptor tool,IntentContract contract,RiskAssessment assessment,String owner);
        ExecutionResult resolve(UUID runId,UUID approvalId,String owner,boolean approve,IntentContract contract);
        List<ApprovalRequest> approvals(UUID runId,String owner);
        void cancel(UUID runId,String owner);
    }
}
