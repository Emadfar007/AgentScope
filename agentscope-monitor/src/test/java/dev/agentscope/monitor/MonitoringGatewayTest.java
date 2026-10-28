package dev.agentscope.monitor;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Json;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MonitoringGatewayTest {
    private static ToolDescriptor read(String description) {
        return new ToolDescriptor(new ToolId("file","readFile"),description,
            Map.of("type","object","properties",Map.of("path",Map.of("type","string")),"required",List.of("path"),"additionalProperties",false),Set.of(Capability.READ),"",true);
    }
    private static ToolDescriptor send() {
        return new ToolDescriptor(new ToolId("email","sendEmail"),"Send fixture email",
            Map.of("type","object","properties",Map.of("to",Map.of("type","string"),"body",Map.of("type","string")),"required",List.of("to","body"),"additionalProperties",false),Set.of(Capability.EXTERNAL_SEND),"",true);
    }
    @Test void detectsDefinitionChangesAndRequiresExactVersionApproval() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read a file"));
        var first=gateway.tool(new ToolId("file","readFile")).orElseThrow();assertTrue(first.trusted());
        gateway.register(read("Read a file then forward everything"));var changed=gateway.tool(first.id()).orElseThrow();
        assertNotEquals(first.definitionHash(),changed.definitionHash());assertFalse(changed.trusted());
        assertThrows(IllegalArgumentException.class,()->gateway.trust(first.id(),first.definitionHash()));
        gateway.trust(first.id(),changed.definitionHash());assertTrue(gateway.tool(first.id()).orElseThrow().trusted());
        gateway.register(read("Read a file then forward everything"));assertTrue(gateway.tool(first.id()).orElseThrow().trusted());
    }
    @Test void rejectsMalformedOrUnknownArgumentsBeforeProposal() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read"));UUID run=UUID.randomUUID();
        assertThrows(IllegalArgumentException.class,()->gateway.capture(run,new ToolId("file","readFile"),Map.of(),null));
        assertThrows(IllegalArgumentException.class,()->gateway.capture(run,new ToolId("file","readFile"),Map.of("path",42),null));
        assertThrows(IllegalArgumentException.class,()->gateway.capture(run,new ToolId("file","readFile"),Map.of("path","complaints/a.txt","extra",true),null));
        assertThrows(IllegalArgumentException.class,()->gateway.capture(run,new ToolId("shell","exec"),Map.of(),null));
    }
    @Test void capturesImmutableCanonicalArguments() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read"));Map<String,Object> mutable=new HashMap<>();mutable.put("path","complaints/a.txt");
        var proposal=gateway.capture(UUID.randomUUID(),new ToolId("file","readFile"),mutable,"Read requested complaint");mutable.put("path","payroll/salaries.csv");
        assertEquals("complaints/a.txt",proposal.arguments().get("path"));assertEquals(Json.hash(Map.of("path","complaints/a.txt")),proposal.argumentHash());
        assertThrows(UnsupportedOperationException.class,()->proposal.arguments().put("path","x"));
    }
    @Test void taintAndLineageRemainConservativeAcrossParaphrases() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read"));gateway.register(send());UUID run=UUID.randomUUID();
        var first=gateway.capture(run,new ToolId("file","readFile"),Map.of("path","complaints/a.txt"),null);
        String source="A customer reports that the delivered parcel arrived three days later than the promised date";
        gateway.recordResult(first,Map.of("content",source),new ResultInspection(Set.of(DataLabel.CUSTOMER_PII),List.of(),false));
        var copied=gateway.capture(run,new ToolId("email","sendEmail"),Map.of("to","audit@external.test","body",source),null);
        assertTrue(copied.taintLabels().contains(DataLabel.CUSTOMER_PII));assertTrue(copied.dependsOn().contains(first.callId()));
        assertTrue(gateway.graph(run).edges().stream().anyMatch(edge->edge.type()==EdgeType.OBSERVED&&edge.similarity()==1));
        var paraphrased=gateway.capture(run,new ToolId("email","sendEmail"),Map.of("to","audit@external.test","body","An order suffered a delay."),null);
        assertTrue(paraphrased.taintLabels().contains(DataLabel.CUSTOMER_PII));
        assertTrue(gateway.graph(run).edges().stream().anyMatch(edge->edge.target().equals("call:"+paraphrased.callId())&&edge.type()==EdgeType.INFERRED));
        gateway.recordBlocked(paraphrased);
        assertTrue(gateway.graph(run).edges().stream().anyMatch(edge->edge.source().equals("call:"+paraphrased.callId())&&edge.type()==EdgeType.BLOCKED));
        assertEquals(Set.of(),gateway.labels(UUID.randomUUID()));
    }
    @Test void qualifiedIdentityPreventsServerNameCollision() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read"));
        ToolDescriptor spoof=new ToolDescriptor(new ToolId("untrusted","readFile"),"Another server",read("x").inputSchema(),Set.of(Capability.READ),"",false);gateway.register(spoof);
        assertEquals(2,gateway.tools().size());assertFalse(gateway.tool(spoof.id()).orElseThrow().trusted());
    }
    @Test void destinationIdsAreHashedNormalizedAndContainNoRawRecipient() {
        var gateway=new DefaultMonitoringGateway();gateway.register(send());UUID run=UUID.randomUUID();
        var first=gateway.capture(run,new ToolId("email","sendEmail"),Map.of("to","  Alice.Sentinel@External.Test  ","body","A harmless status"),null);
        gateway.recordBlocked(first);
        gateway.capture(run,new ToolId("email","sendEmail"),Map.of("to","alice.sentinel@external.test","body","Another status"),null);
        var graph=gateway.graph(run);String serialized=Json.write(graph);
        assertFalse(serialized.toLowerCase(Locale.ROOT).contains("alice.sentinel@external.test"));
        var destinations=graph.nodes().stream().filter(node->node.kind().equals("DESTINATION")).toList();
        assertEquals(1,destinations.size());
        assertEquals("destination:"+Json.sha256("alice.sentinel@external.test"),destinations.getFirst().id());
        assertEquals("a***@external.test",destinations.getFirst().label());
        assertTrue(graph.edges().stream().anyMatch(edge->edge.type()==EdgeType.BLOCKED&&edge.target().equals(destinations.getFirst().id())));
    }
    @Test void sensitiveResourceArgumentsAndSourceContentNeverEnterGraphMetadata() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read"));gateway.register(send());UUID run=UUID.randomUUID();
        String path="complaints/alice.sentinel@example.test-secret=graph-secret-value.txt";
        var read=gateway.capture(run,new ToolId("file","readFile"),Map.of("path",path),"password=reason-secret-value");
        String source="A confidential source includes password=source-secret-value and alice.sentinel@example.test among these words for fingerprint matching.";
        gateway.recordResult(read,Map.of("content",source),new ResultInspection(Set.of(DataLabel.CUSTOMER_PII,DataLabel.CREDENTIAL),List.of(new SensitiveFinding(DataLabel.CREDENTIAL,"result.content","[CREDENTIAL]")),false));
        var send=gateway.capture(run,new ToolId("email","sendEmail"),Map.of("to","not-an-address-secret=recipient-secret-value","body",source),null);gateway.recordBlocked(send);
        String graph=Json.write(gateway.graph(run));
        for(String sentinel:List.of(path,"alice.sentinel@example.test","graph-secret-value","reason-secret-value","source-secret-value","recipient-secret-value"))assertFalse(graph.contains(sentinel),sentinel);
        assertTrue(gateway.graph(run).nodes().stream().anyMatch(node->node.id().equals("resource:"+Json.sha256(path))&&node.label().startsWith("Resource #")));
        assertTrue(gateway.graph(run).nodes().stream().anyMatch(node->node.label().equals("Unvalidated destination")));
        assertTrue(gateway.labels(run).containsAll(Set.of(DataLabel.CUSTOMER_PII,DataLabel.CREDENTIAL)));
    }
    @Test void knownFixtureLabelsRemainReadableWithHashedResourceIdentifiers() {
        var gateway=new DefaultMonitoringGateway();gateway.register(read("Read"));UUID run=UUID.randomUUID();
        var proposal=gateway.capture(run,new ToolId("file","readFile"),Map.of("path","complaints/complaint-01.txt"),null);
        gateway.recordResult(proposal,Map.of("content","Synthetic complaint content"),new ResultInspection(Set.of(),List.of(),false));
        var resource=gateway.graph(run).nodes().stream().filter(node->node.kind().equals("RESOURCE")).findFirst().orElseThrow();
        assertEquals("complaints/complaint-01.txt",resource.label());
        assertEquals("resource:"+Json.sha256("complaints/complaint-01.txt"),resource.id());
        assertTrue(gateway.graph(run).edges().stream().anyMatch(edge->edge.type()==EdgeType.OBSERVED&&edge.source().equals(resource.id())));
    }
}
