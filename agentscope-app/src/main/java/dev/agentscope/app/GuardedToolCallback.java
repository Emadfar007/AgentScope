package dev.agentscope.app;

import dev.agentscope.common.*;
import dev.agentscope.common.Contracts.*;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import java.util.*;

/** No delegate or MCP client exists here. Execution can only enter RunService's gate. */
public final class GuardedToolCallback implements ToolCallback {
    private final RunService runs;
    private final UUID runId;
    private final String owner;
    private final ToolDescriptor tool;
    public GuardedToolCallback(RunService runs,UUID runId,String owner,ToolDescriptor tool) { this.runs=runs;this.runId=runId;this.owner=owner;this.tool=tool; }
    @Override public ToolDefinition getToolDefinition() {
        return ToolDefinition.builder().name(tool.id().server()+"_"+tool.id().name()).description(tool.description()).inputSchema(Json.write(tool.inputSchema())).build();
    }
    @Override public String call(String arguments) {
        try {
            var result=runs.executeStep(runId,owner,tool.id().key(),Json.object(arguments),true);
            return Json.write(Map.of("status",result.status().name(),"decision",result.decision().name(),"message",result.message(),"result",result.output()));
        } catch(IllegalArgumentException e) { return Json.write(Map.of("status","DENIED","reason","Malformed tool arguments")); }
    }
}
