package dev.agentscope.app;

import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RedactionTest {
    @Test void validatedAuditIdentifiersRemainCorrelatableWithoutExemptingContent() {
        String id="00000000-0000-4000-8000-000000000003";
        String hash="0".repeat(64);
        var safe=Redaction.map(Map.of("callId",id,"argumentHash",hash,"body",id,"to","audit@example.test","phone","+1-202-555-0103"));
        assertEquals(id,safe.get("callId"));assertEquals(hash,safe.get("argumentHash"));
        assertEquals("[content omitted]",safe.get("body"));assertEquals("[email]",safe.get("to"));assertEquals("[number]",safe.get("phone"));
    }
    @Test void invalidMetadataCannotBypassOrdinaryRedaction() {
        var safe=Redaction.map(Map.of("callId","person@example.test","argumentHash","password=private-value"));
        assertEquals("[email]",safe.get("callId"));assertEquals("[secret]",safe.get("argumentHash"));
    }
}
