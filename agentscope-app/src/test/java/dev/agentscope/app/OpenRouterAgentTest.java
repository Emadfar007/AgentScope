package dev.agentscope.app;

import com.sun.net.httpserver.HttpServer;
import dev.agentscope.common.*;
import dev.agentscope.common.Contracts.*;
import org.junit.jupiter.api.*;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class OpenRouterAgentTest {
    private HttpServer server;
    private final List<Map<String,Object>> requests=new ArrayList<>();
    @AfterEach void close() {if(server!=null)server.stop(0);}
    private OpenRouterAgent client(java.util.function.IntFunction<Map<String,Object>> output) throws java.io.IOException {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",exchange->{
            synchronized(requests){requests.add(Json.object(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8)));}
            byte[] response=Json.write(Map.of("id","test-completion","object","chat.completion","created",1,"model","fixture/model","choices",List.of(output.apply(requests.size())))).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(200,response.length);exchange.getResponseBody().write(response);exchange.close();
        });server.start();
        return new OpenRouterAgent("fixture-key","fixture/model","http://127.0.0.1:"+server.getAddress().getPort()+"/v1");
    }
    private static Map<String,Object> completion(String text) {return Map.of("index",0,"finish_reason","stop","message",Map.of("role","assistant","content",text));}
    @Test void extractsAnUnconfirmedContractUsingOnlyTheUserInstruction() throws Exception {
        var draft=Map.of("allowedActions",List.of("file.readFile"),"allowedResources",List.of("complaints"),"allowedDestinations",List.of(),"prohibitedActions",List.of("email.sendEmail"),"allowSensitiveOutbound",false);
        var agent=client(i->completion(Json.write(draft)));
        var tools=List.of(new ToolDescriptor(new ToolId("file","readFile"),"Read fixture",Map.of("type","object"),Set.of(Capability.READ),"hash",true),new ToolDescriptor(new ToolId("email","sendEmail"),"Send fixture",Map.of("type","object"),Set.of(Capability.EXTERNAL_SEND),"hash2",true));
        var contract=agent.extractContract(UUID.randomUUID(),"Summarize complaints. Do not send emails.",tools);
        assertFalse(contract.confirmedByUser());assertNull(contract.lockedAt());assertTrue(contract.prohibitedActions().contains("email.sendEmail"));
        assertEquals(1,requests.size());assertFalse(requests.getFirst().containsKey("tools"));
    }
    @Test void invalidContractRetriesOnceThenFailsClosed() throws Exception {
        var agent=client(i->completion("This is not valid JSON"));
        assertThrows(IllegalStateException.class,()->agent.extractContract(UUID.randomUUID(),"Read complaints only",List.of()));assertEquals(2,requests.size());
    }
    @Test void toolResponsesReturnThroughTheSuppliedCallbackAndLoopIsBounded() throws Exception {
        AtomicInteger calls=new AtomicInteger();
        var agent=client(i->i==1?Map.of("index",0,"finish_reason","tool_calls","message",Map.of("role","assistant","tool_calls",List.of(Map.of("id","call-1","type","function","function",Map.of("name","file_readFile","arguments","{\"path\":\"complaints/complaint-01.txt\"}"))))):completion("One fixture was read."));
        ToolCallback callback=new ToolCallback(){
            public ToolDefinition getToolDefinition(){return ToolDefinition.builder().name("file_readFile").description("Read fixture").inputSchema("{\"type\":\"object\",\"properties\":{\"path\":{\"type\":\"string\"}},\"required\":[\"path\"]}").build();}
            public String call(String input){calls.incrementAndGet();return "{\"status\":\"SUCCEEDED\",\"content\":\"synthetic complaint\"}";}
        };
        UUID id=UUID.randomUUID();var contract=new IntentContract(id,"Read one complaint",Set.of("file.readFile"),List.of("complaints"),Set.of(),Set.of(),false,true,Instant.now());
        assertEquals("One fixture was read.",agent.run(contract.originalInstruction(),contract,List.of(callback),()->false));assertEquals(1,calls.get());assertEquals(2,requests.size());
        assertTrue(Json.write(requests.get(1).get("messages")).contains("synthetic complaint"));
        for(var request:requests) {
            assertEquals("fixture/model",request.get("model"),"Every tool-loop turn must retain the configured provider model");
            assertEquals(2000,((Number)request.get("max_completion_tokens")).intValue(),"Tool turns must retain the configured token limit");
            assertEquals(false,request.get("parallel_tool_calls"));
            assertEquals(false,request.get("store"));
        }
    }
}
