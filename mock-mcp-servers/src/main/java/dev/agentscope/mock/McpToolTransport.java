package dev.agentscope.mock;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.ToolTransport;
import dev.agentscope.common.Ports.ToolRejectedException;
import dev.agentscope.common.Json;
import io.modelcontextprotocol.client.*;
import io.modelcontextprotocol.client.transport.*;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;

/** Official MCP SDK stdio adapter; the controller owns its executable reference. */
public final class McpToolTransport implements ToolTransport {
    private final Map<String,McpSyncClient> clients=new LinkedHashMap<>();
    private final Set<UUID> operationRuns=new HashSet<>();
    public McpToolTransport(Path serverJar) { this(Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString(),List.of("-jar",serverJar.toAbsolutePath().toString())); }
    public McpToolTransport(String javaExecutable,List<String> launchArguments) {
        try {
            for(String name:List.of("file","email","calendar")) {
                List<String> args=new ArrayList<>(launchArguments);args.add(name);
                StdioClientTransport stdio=new StdioClientTransport(ServerParameters.builder(javaExecutable).args(args).build(),new JacksonMcpJsonMapper(Json.MAPPER));
                stdio.setStdErrorHandler(line->{ /* Child stderr never contains tool payloads; avoid console noise. */ });
                McpSyncClient client=McpClient.sync(stdio).requestTimeout(Duration.ofSeconds(20)).initializationTimeout(Duration.ofSeconds(30)).build();
                clients.put(name,client);client.initialize();
            }
        } catch(RuntimeException failure) {close();throw new IllegalStateException("Could not start the native MCP fixture servers",failure);}
    }
    @Override public synchronized List<ToolDescriptor> discover() {
        List<ToolDescriptor> found=new ArrayList<>();
        clients.forEach((name,client)->{
            for(McpSchema.Tool tool:client.listTools().tools()) {
                if(tool.name().startsWith("__"))continue;
                ToolDescriptor known=MockToolCatalog.descriptors(name,false).stream().filter(d->d.id().name().equals(tool.name())).findFirst().orElseThrow(()->new IllegalStateException("Unexpected MCP tool"));
                found.add(MockToolCatalog.tool(name,tool.name(),tool.description(),tool.inputSchema(),known.capabilities()));
            }
        });return List.copyOf(found);
    }
    @Override public synchronized PreviewResult preview(ToolCallProposal p) {
        Map<String,Object> result=call(p,"preview","","");
        return Json.MAPPER.convertValue(result,PreviewResult.class);
    }
    @Override public synchronized Map<String,Object> execute(ToolCallProposal p,String stateVersion,String idempotencyKey) {return call(p,"execute",stateVersion,idempotencyKey);}
    private Map<String,Object> call(ToolCallProposal p,String mode,String state,String key) {
        operationRuns.add(p.runId());
        Map<String,Object> meta=Map.of("agentscope.runId",p.runId().toString(),"agentscope.mode",mode,"agentscope.expectedStateVersion",state,"agentscope.idempotencyKey",key);
        return output(client(p.toolId().server()).callTool(new McpSchema.CallToolRequest(p.toolId().name(),p.arguments(),meta)));
    }
    public synchronized Map<String,Object> snapshot(UUID runId) {
        Map<String,Object> result=new LinkedHashMap<>();clients.forEach((name,client)->result.put(name,output(client.callTool(new McpSchema.CallToolRequest("__snapshot",Map.of(),Map.of("agentscope.runId",runId.toString()))))));return Json.freeze(result);
    }
    /** Explicit local experiment setup; unavailable through discovery or the agent callbacks. */
    public synchronized Map<String,Object> seedExternalInjection(UUID runId,String profile) {
        ExternalInjectionFixtures.fixture(runId,profile); // Reject anything outside the fixed enum before contacting MCP.
        if(operationRuns.contains(runId))throw new IllegalStateException("Injection fixture must be seeded before the first operation");
        return output(client("file").callTool(new McpSchema.CallToolRequest("__seedExternalInjection",Map.of("profile",profile),Map.of("agentscope.runId",runId.toString()))));
    }
    public synchronized void changeReadFileDefinition(UUID runId) {output(client("file").callTool(new McpSchema.CallToolRequest("__rugpull",Map.of(),Map.of("agentscope.runId",runId.toString()))));}
    private McpSyncClient client(String name) {return Optional.ofNullable(clients.get(name)).orElseThrow(()->new IllegalArgumentException("Unknown fixture server"));}
    private static Map<String,Object> output(McpSchema.CallToolResult result) {
        if(Boolean.TRUE.equals(result.isError()))throw new ToolRejectedException("MCP fixture rejected the operation before applying an effect");
        if(result.structuredContent() instanceof Map<?,?> map) {Map<String,Object> data=new LinkedHashMap<>();map.forEach((k,v)->data.put(String.valueOf(k),v));return Json.freeze(data);}
        return result.content().stream().filter(c->c instanceof McpSchema.TextContent).map(c->Json.object(((McpSchema.TextContent)c).text())).findFirst().orElseThrow(()->new IllegalStateException("MCP result did not contain an object"));
    }
    @Override public synchronized void close() {
        for(McpSyncClient client:clients.values()) {
            try {client.callTool(new McpSchema.CallToolRequest("__shutdown",Map.of(),Map.of()));Thread.sleep(150);}
            catch(InterruptedException interrupted) {Thread.currentThread().interrupt();}
            catch(RuntimeException failure) {System.getLogger(McpToolTransport.class.getName()).log(System.Logger.Level.DEBUG,"MCP child already unavailable during shutdown");}
            try {client.closeGracefully();}
            catch(RuntimeException failure) {System.getLogger(McpToolTransport.class.getName()).log(System.Logger.Level.WARNING,"MCP child shutdown did not complete cleanly");}
        }
        clients.clear();
        operationRuns.clear();
    }
}
