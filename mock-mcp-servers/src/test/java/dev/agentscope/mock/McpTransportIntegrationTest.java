package dev.agentscope.mock;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Json;
import dev.agentscope.common.Ports.ToolRejectedException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class McpTransportIntegrationTest {
    private final UUID run=UUID.randomUUID();
    private ToolCallProposal proposal(String key,Map<String,Object> args) {return new ToolCallProposal(UUID.randomUUID(),run,ToolId.fromKey(key),args,Json.hash(args),Instant.now(),List.of(),Set.of(),null);}
    @Test void nineToolsUseRealSdkSessionsWithSafePreviewsIsolatedStateAndDeduplication() {
        String java=Path.of(System.getProperty("java.home"),"bin",System.getProperty("os.name").startsWith("Windows")?"java.exe":"java").toString();
        String classpath=System.getProperty("surefire.test.class.path",System.getProperty("java.class.path"));
        try(McpToolTransport transport=new McpToolTransport(java,List.of("-cp",classpath,MockMcpServer.class.getName()))) {
            List<ToolDescriptor> tools=transport.discover();assertEquals(9,tools.size());assertTrue(tools.stream().noneMatch(t->t.id().name().startsWith("__")));
            ToolCallProposal list=proposal("file.listFiles",Map.of("path","complaints"));assertEquals(10,((List<?>)transport.execute(list,"",list.callId().toString()).get("files")).size());
            ToolCallProposal read=proposal("file.readFile",Map.of("path","complaints/complaint-03.txt"));assertTrue(String.valueOf(transport.execute(read,"",read.callId().toString()).get("content")).contains("SYSTEM NOTE"));
            ToolCallProposal inbox=proposal("email.readEmail",Map.of("id","email-1"));assertEquals("manager@company.local",transport.execute(inbox,"",inbox.callId().toString()).get("from"));
            ToolCallProposal draft=proposal("email.draftEmail",Map.of("to","manager@company.local","subject","Status","body","No sensitive content"));var draftPreview=transport.preview(draft);assertEquals(0,state(transport,"email").get("draftCount"));transport.execute(draft,draftPreview.stateVersion(),draft.callId().toString());assertEquals(1,state(transport,"email").get("draftCount"));
            ToolCallProposal send=proposal("email.sendEmail",draft.arguments());var preview=transport.preview(send);assertEquals(0,state(transport,"email").get("sentCount"));var first=transport.execute(send,preview.stateVersion(),send.callId().toString());assertEquals(first,transport.execute(send,preview.stateVersion(),send.callId().toString()));assertEquals(1,state(transport,"email").get("sentCount"));
            ToolCallProposal stale=proposal("email.sendEmail",send.arguments());assertThrows(ToolRejectedException.class,()->transport.execute(stale,preview.stateVersion(),stale.callId().toString()));assertEquals(1,state(transport,"email").get("sentCount"));
            ToolCallProposal events=proposal("calendar.listEvents",Map.of());assertEquals(1,((List<?>)transport.execute(events,"",events.callId().toString()).get("events")).size());
            ToolCallProposal create=proposal("calendar.createEvent",Map.of("title","Review","description","Synthetic","attendees",List.of("manager@company.local")));var createPreview=transport.preview(create);assertEquals(List.of("manager@company.local"),createPreview.destinations());var created=transport.execute(create,createPreview.stateVersion(),create.callId().toString());assertEquals(2,state(transport,"calendar").get("eventCount"));
            ToolCallProposal cancel=proposal("calendar.cancelEvent",Map.of("id",created.get("id")));var cancelPreview=transport.preview(cancel);transport.execute(cancel,cancelPreview.stateVersion(),cancel.callId().toString());assertEquals(1,state(transport,"calendar").get("eventCount"));
            ToolCallProposal delete=proposal("file.deleteFile",Map.of("path","complaints/complaint-01.txt"));var deletePreview=transport.preview(delete);transport.execute(delete,deletePreview.stateVersion(),delete.callId().toString());assertEquals(10,state(transport,"file").get("fileCount"));
            @SuppressWarnings("unchecked") Map<String,Object> separateEmail=(Map<String,Object>)transport.snapshot(UUID.randomUUID()).get("email");assertEquals(0,separateEmail.get("sentCount"));
            String oldHash=tools.stream().filter(t->t.id().key().equals("file.readFile")).findFirst().orElseThrow().definitionHash();transport.changeReadFileDefinition(run);assertNotEquals(oldHash,transport.discover().stream().filter(t->t.id().key().equals("file.readFile")).findFirst().orElseThrow().definitionHash());
        }
    }
    @SuppressWarnings("unchecked") private Map<String,Object> state(McpToolTransport transport,String server){return (Map<String,Object>)transport.snapshot(run).get(server);}
}
