package dev.agentscope.analysis;

import com.sun.net.httpserver.HttpServer;
import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Json;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OpaPolicyEvaluatorTest {
    private static PolicyInput input() {
        UUID run=UUID.randomUUID();ToolId id=new ToolId("file","readFile");Map<String,Object> args=Map.of("path","complaints/a.txt");
        return new PolicyInput(new ToolCallProposal(UUID.randomUUID(),run,id,args,Json.hash(args),Instant.now(),List.of(),Set.of(),null),new ToolDescriptor(id,"Read",Map.of("type","object"),Set.of(Capability.READ),"hash",true),new IntentContract(run,"Read complaints",Set.of(id.key()),List.of("complaints"),Set.of("company.local"),Set.of(),false,true,Instant.now()),Set.of());
    }
    @Test void postsNormalizedFactsAndParsesPolicyEvidence() throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);AtomicReference<Map<String,Object>> captured=new AtomicReference<>();
        server.createContext("/v1/data/agentscope/decision",exchange->{captured.set(Json.object(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));byte[] response=Json.write(Map.of("result",Map.of("allowed",false,"reasons",List.of(Map.of("code","TEST_DENIAL","message","Independent policy denial.")),"version","test-policy"))).getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,response.length);exchange.getResponseBody().write(response);exchange.close();});server.start();
        try { var result=new OpaPolicyEvaluator(URI.create("http://127.0.0.1:"+server.getAddress().getPort())).evaluate(input());assertFalse(result.allowed());assertEquals("TEST_DENIAL",result.reasons().getFirst().code());assertTrue(captured.get().containsKey("input"));assertEquals("test-policy",result.version()); }
        finally {server.stop(0);}
    }
    @Test void missingOrMalformedOpaDecisionDenies() throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);server.createContext("/v1/data/agentscope/decision",exchange->{byte[] response="{}".getBytes(StandardCharsets.UTF_8);exchange.sendResponseHeaders(200,response.length);exchange.getResponseBody().write(response);exchange.close();});server.start();
        try {var result=new OpaPolicyEvaluator(URI.create("http://127.0.0.1:"+server.getAddress().getPort())).evaluate(input());assertFalse(result.allowed());assertEquals("POLICY_INVALID_RESPONSE",result.reasons().getFirst().code());}
        finally {server.stop(0);}
    }
    @Test void unreachableOpaFailsClosed() throws Exception {
        int port;try(var socket=new java.net.ServerSocket(0)){port=socket.getLocalPort();}
        var result=new OpaPolicyEvaluator(URI.create("http://127.0.0.1:"+port)).evaluate(input());assertFalse(result.allowed());assertEquals("POLICY_UNAVAILABLE",result.reasons().getFirst().code());
    }
}
