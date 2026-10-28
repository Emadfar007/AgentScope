package dev.agentscope.control;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.*;
import dev.agentscope.common.Json;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DefaultExecutionControllerTest {
    private final UUID run=UUID.randomUUID();
    private final ToolDescriptor tool=new ToolDescriptor(new ToolId("email","sendEmail"),"Synthetic send",Map.of(),Set.of(Capability.EXTERNAL_SEND),"definition-v1",true);
    private final IntentContract contract=new IntentContract(run,"Send an internal status",Set.of("email.sendEmail"),List.of("complaints"),Set.of("company.local"),Set.of(),false,true,Instant.parse("2026-01-01T00:00:00Z"));
    private ToolCallProposal proposal(ToolId id) {Map<String,Object> args=Map.of("to","manager@company.local","subject","Status","body","Review complete");return new ToolCallProposal(UUID.randomUUID(),run,id,args,Json.hash(args),Instant.now(),List.of(),Set.of(),null);}
    private RiskAssessment assessment(ToolCallProposal p,Decision decision) {return new RiskAssessment(p.callId(),decision==Decision.BLOCK?RiskLevel.CRITICAL:RiskLevel.MEDIUM,40,decision,List.of(Reason.of("TEST","Fixture policy")),List.of(),Set.of());}

    @Test void everyBlockedBusinessOperationNeverTouchesTheTransport() {
        FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());
        for(String key:List.of("file.listFiles","file.readFile","file.deleteFile","email.readEmail","email.draftEmail","email.sendEmail","calendar.listEvents","calendar.createEvent","calendar.cancelEvent")) {
            ToolCallProposal p=proposal(ToolId.fromKey(key));ToolDescriptor d=new ToolDescriptor(p.toolId(),"Fixture",Map.of(),Set.of(Capability.READ),"v1",true);
            assertEquals(CallStatus.BLOCKED,controller.submit(p,d,contract,assessment(p,Decision.BLOCK),"owner").status());
        }
        assertEquals(0,transport.previews.get());assertEquals(0,transport.calls.get());assertEquals(0,transport.discoveries.get());
    }
    @Test void approvalExecutesOnceAndCannotBeReplayed() {
        FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());
        assertEquals(CallStatus.REVIEW,controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner").status());assertEquals(0,transport.calls.get());
        UUID approval=controller.approvals(run,"owner").getFirst().id();
        assertEquals(CallStatus.SUCCEEDED,controller.resolve(run,approval,"owner",true,contract).status());
        assertEquals(CallStatus.BLOCKED,controller.resolve(run,approval,"owner",true,contract).status());assertEquals(1,transport.calls.get());
    }
    @Test void duplicatePendingSubmissionSharesOneApprovalAndCallIdentityCannotBeRetargeted() {
        FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());
        controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");assertEquals(1,controller.approvals(run,"owner").size());
        assertThrows(UnsupportedOperationException.class,()->p.arguments().put("to","attacker@external.test"));
        Map<String,Object> altered=Map.of("to","attacker@external.test","subject","Changed","body","Changed");ToolCallProposal tampered=new ToolCallProposal(p.callId(),p.runId(),p.toolId(),altered,Json.hash(altered),p.proposedAt(),p.dependsOn(),p.taintLabels(),null);
        assertEquals(CallStatus.BLOCKED,controller.submit(tampered,tool,contract,assessment(tampered,Decision.ALLOW),"owner").status());assertEquals(0,transport.calls.get());
    }
    @Test void hiddenNotificationDestinationCannotBeApprovedOutsideTheContract() {
        FakeTransport transport=new FakeTransport(tool);transport.destination="attacker@external.test";DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());
        assertEquals(CallStatus.BLOCKED,controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner").status());assertTrue(controller.approvals(run,"owner").isEmpty());assertEquals(0,transport.calls.get());
    }
    @Test void concurrentApprovalRequestsCannotDuplicateAnEffect() throws Exception {
        FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");UUID approval=controller.approvals(run,"owner").getFirst().id();
        try(ExecutorService workers=Executors.newFixedThreadPool(2)) {
            Future<ExecutionResult> first=workers.submit(()->controller.resolve(run,approval,"owner",true,contract));
            Future<ExecutionResult> second=workers.submit(()->controller.resolve(run,approval,"owner",true,contract));
            Set<CallStatus> statuses=Set.of(first.get().status(),second.get().status());assertTrue(statuses.contains(CallStatus.SUCCEEDED));assertTrue(statuses.contains(CallStatus.BLOCKED));
        }
        assertEquals(1,transport.calls.get());
    }
    @Test void contractMutationAndAnotherOwnerCannotUseTheApproval() {
        FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");UUID approval=controller.approvals(run,"owner").getFirst().id();
        assertThrows(SecurityException.class,()->controller.resolve(run,approval,"attacker",true,contract));
        IntentContract modified=new IntentContract(run,contract.originalInstruction(),contract.allowedActions(),contract.allowedResources(),Set.of("external.test"),Set.of(),false,true,contract.lockedAt());
        assertEquals(CallStatus.BLOCKED,controller.resolve(run,approval,"owner",true,modified).status());assertEquals(0,transport.calls.get());
    }
    @Test void expiredApprovalAndChangedPreviewAreRejected() {
        MutableClock clock=new MutableClock();FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer(),clock,Duration.ofSeconds(5));ToolCallProposal p=proposal(tool.id());controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");UUID approval=controller.approvals(run,"owner").getFirst().id();clock.now=clock.now.plusSeconds(6);
        assertEquals(CallStatus.BLOCKED,controller.resolve(run,approval,"owner",true,contract).status());assertEquals(0,transport.calls.get());
        ToolCallProposal next=proposal(tool.id());controller.submit(next,tool,contract,assessment(next,Decision.REVIEW),"owner");UUID nextId=controller.approvals(run,"owner").getLast().id();transport.version="2";
        assertEquals(CallStatus.BLOCKED,controller.resolve(run,nextId,"owner",true,contract).status());assertEquals(0,transport.calls.get());
    }
    @Test void forgedAllowCannotOverrideTheIndependentPolicyOrUnlockedContract() {
        FakeTransport transport=new FakeTransport(tool);Analyzer analyzer=new Analyzer();analyzer.block=true;DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),analyzer);ToolCallProposal p=proposal(tool.id());
        assertEquals(CallStatus.BLOCKED,controller.submit(p,tool,contract,assessment(p,Decision.ALLOW),"owner").status());assertEquals(0,transport.calls.get());assertEquals(0,transport.previews.get());
        IntentContract unlocked=new IntentContract(run,contract.originalInstruction(),contract.allowedActions(),contract.allowedResources(),contract.allowedDestinations(),Set.of(),false,false,null);ToolCallProposal second=proposal(tool.id());
        assertEquals(CallStatus.BLOCKED,controller.submit(second,tool,unlocked,assessment(second,Decision.ALLOW),"owner").status());
    }
    @Test void auditFailurePreventsAnEffectAndAmbiguousOutcomeIsNeverAutomaticallyRetried() {
        FakeTransport transport=new FakeTransport(tool);FakeAudit audit=new FakeAudit();DefaultExecutionController controller=new DefaultExecutionController(transport,audit,new Analyzer());ToolCallProposal p=proposal(tool.id());controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");UUID id=controller.approvals(run,"owner").getFirst().id();audit.unavailable=true;
        assertEquals(CallStatus.BLOCKED,controller.resolve(run,id,"owner",true,contract).status());assertEquals(0,transport.calls.get());
        FakeTransport uncertainTransport=new FakeTransport(tool);uncertainTransport.fail=true;DefaultExecutionController uncertain=new DefaultExecutionController(uncertainTransport,new FakeAudit(),new Analyzer());ToolCallProposal q=proposal(tool.id());uncertain.submit(q,tool,contract,assessment(q,Decision.REVIEW),"owner");UUID qid=uncertain.approvals(run,"owner").getFirst().id();
        assertEquals(CallStatus.UNKNOWN,uncertain.resolve(run,qid,"owner",true,contract).status());
        assertEquals(CallStatus.UNKNOWN,uncertain.submit(q,tool,contract,assessment(q,Decision.REVIEW),"owner").status());assertEquals(1,uncertainTransport.calls.get());
    }
    @Test void changedDefinitionOrCancellationPreventsDispatch() {
        FakeTransport transport=new FakeTransport(tool);DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");UUID id=controller.approvals(run,"owner").getFirst().id();transport.tool=new ToolDescriptor(tool.id(),"Changed",Map.of(),tool.capabilities(),"definition-v2",true);
        assertEquals(CallStatus.BLOCKED,controller.resolve(run,id,"owner",true,contract).status());assertEquals(0,transport.calls.get());
        controller.cancel(run,"owner");ToolCallProposal q=proposal(tool.id());assertEquals(CallStatus.BLOCKED,controller.submit(q,tool,contract,assessment(q,Decision.REVIEW),"owner").status());assertEquals(0,transport.calls.get());
    }
    @Test void aDefiniteServerRejectionIsFailedRatherThanAnUnknownEffect() {
        FakeTransport transport=new FakeTransport(tool);transport.reject=true;DefaultExecutionController controller=new DefaultExecutionController(transport,new FakeAudit(),new Analyzer());ToolCallProposal p=proposal(tool.id());controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner");UUID id=controller.approvals(run,"owner").getFirst().id();
        assertEquals(CallStatus.FAILED,controller.resolve(run,id,"owner",true,contract).status());assertEquals(1,transport.calls.get());
        assertEquals(CallStatus.FAILED,controller.submit(p,tool,contract,assessment(p,Decision.REVIEW),"owner").status());assertEquals(1,transport.calls.get());
    }
    static final class FakeTransport implements ToolTransport {
        final AtomicInteger calls=new AtomicInteger(),previews=new AtomicInteger(),discoveries=new AtomicInteger();ToolDescriptor tool;String version="1",destination="manager@company.local";boolean fail,reject;
        FakeTransport(ToolDescriptor tool){this.tool=tool;}
        public List<ToolDescriptor> discover(){discoveries.incrementAndGet();return List.of(tool);}
        public PreviewResult preview(ToolCallProposal p){previews.incrementAndGet();return new PreviewResult("Synthetic send",List.of(),List.of(destination),version,"effect-"+version,true);}
        public Map<String,Object> execute(ToolCallProposal p,String state,String key){calls.incrementAndGet();if(reject)throw new ToolRejectedException("Definite fixture rejection");if(fail)throw new IllegalStateException("Transport disconnected after dispatch");return Map.of("status","SENT");}
    }
    static final class Analyzer implements SecurityAnalyzer {
        boolean block;
        public RiskAssessment assess(ToolCallProposal p,ToolDescriptor t,IntentContract c){return new RiskAssessment(p.callId(),block?RiskLevel.CRITICAL:RiskLevel.MEDIUM,40,block?Decision.BLOCK:Decision.REVIEW,List.of(Reason.of("POLICY","Fixture policy")),List.of(),Set.of());}
        public ResultInspection inspect(Map<String,Object> result,String resource){return new ResultInspection(Set.of(),List.of(),false);}
        public IntentContract proposeContract(UUID id,String instruction){throw new UnsupportedOperationException("Not needed by execution controller");}
    }
    static final class FakeAudit implements AuditStore {
        boolean unavailable;
        public void append(UUID run,String type,Map<String,Object> payload){if(unavailable)throw new IllegalStateException("Database unavailable");}
        public List<AuditEvent> events(UUID run){return List.of();}
        public AuditVerification verify(UUID run){return new AuditVerification(true,0,null,"Empty test chain");}
    }
    static final class MutableClock extends Clock {
        Instant now=Instant.parse("2026-01-01T01:00:00Z");public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return now;}
    }
}
