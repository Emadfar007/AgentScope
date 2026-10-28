package dev.agentscope.app;

import dev.agentscope.common.*;
import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.AuditStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;

/** Chained SQL events with a separate HMAC-authenticated local checkpoint. */
public final class PostgresAuditStore implements AuditStore {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Path checkpoints;
    private final byte[] key;
    public PostgresAuditStore(JdbcTemplate jdbc,PlatformTransactionManager manager,Path runtime) throws java.io.IOException {
        this.jdbc=jdbc;this.transactions=new TransactionTemplate(manager);
        checkpoints=runtime.resolve("audit-checkpoints");Files.createDirectories(checkpoints);
        Path keyPath=runtime.resolve("audit-checkpoint.key");
        if(!Files.exists(keyPath)) { byte[] fresh=new byte[32];new SecureRandom().nextBytes(fresh);Files.write(keyPath,fresh,StandardOpenOption.CREATE_NEW); }
        key=Files.readAllBytes(keyPath);
    }
    @Override public synchronized void append(UUID runId,String type,Map<String,Object> payload) {
        if(!verify(runId).valid()) throw new IllegalStateException("Existing audit history failed integrity verification");
        AuditEvent event=transactions.execute(status->{
            jdbc.queryForObject("select pg_advisory_xact_lock(hashtext(?))",Object.class,runId.toString());
            var previous=jdbc.query("select sequence,record_hash from audit_events where run_id=? order by sequence desc limit 1",(r,n)->Map.entry(r.getLong(1),r.getString(2)),runId);
            long sequence=previous.isEmpty()?1:previous.getFirst().getKey()+1;
            String prev=previous.isEmpty()?"GENESIS":previous.getFirst().getValue();
            Instant time=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
            Map<String,Object> safe=Redaction.map(payload);
            String hash=hash(sequence,runId,type,time,safe,prev);
            jdbc.update("insert into audit_events(run_id,sequence,event_type,occurred_at,payload,prev_hash,record_hash) values (?,?,?,?,?::jsonb,?,?)",runId,sequence,type,Timestamp.from(time),Json.write(safe),prev,hash);
            return new AuditEvent(sequence,runId,type,time,safe,prev,hash);
        });
        if(event==null) throw new IllegalStateException("Audit transaction returned no event");
        Map<String,Object> checkpoint=Map.of("runId",runId.toString(),"sequence",event.sequence(),"hash",event.recordHash());
        Map<String,Object> signed=new TreeMap<>(checkpoint);signed.put("signature",signature(Json.write(checkpoint)));
        try { Path temp=checkpoints.resolve(runId+".tmp");Files.writeString(temp,Json.write(signed));Files.move(temp,checkpoints.resolve(runId+".json"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE); }
        catch(java.io.IOException e) { throw new IllegalStateException("Audit checkpoint could not be persisted",e); }
    }
    @Override public List<AuditEvent> events(UUID runId) {
        return jdbc.query("select * from audit_events where run_id=? order by sequence",(r,n)->new AuditEvent(r.getLong("sequence"),runId,r.getString("event_type"),r.getTimestamp("occurred_at").toInstant(),Json.object(r.getString("payload")),r.getString("prev_hash"),r.getString("record_hash")),runId);
    }
    @Override public synchronized AuditVerification verify(UUID runId) {
        List<AuditEvent> events=events(runId);String prev="GENESIS";long expected=1;
        for(AuditEvent e:events) {
            if(e.sequence()!=expected || !e.prevHash().equals(prev) || !e.recordHash().equals(hash(e.sequence(),runId,e.eventType(),e.occurredAt(),e.payload(),prev)))
                return new AuditVerification(false,(int)expected-1,e.sequence(),"Audit chain mismatch");
            prev=e.recordHash();expected++;
        }
        try {
            Path path=checkpoints.resolve(runId+".json");
            if(!Files.exists(path)) return new AuditVerification(events.isEmpty(),events.size(),null,events.isEmpty()?"No events yet":"Checkpoint missing");
            Map<String,Object> signed=new TreeMap<>(Json.object(Files.readString(path)));String supplied=String.valueOf(signed.remove("signature"));
            boolean good=MessageDigest.isEqual(supplied.getBytes(StandardCharsets.UTF_8),signature(Json.write(signed)).getBytes(StandardCharsets.UTF_8))
                && ((Number)signed.get("sequence")).longValue()==events.size() && prev.equals(signed.get("hash"));
            return new AuditVerification(good,events.size(),good?null:expected,""+(good?"Chain and authenticated checkpoint verified":"Checkpoint mismatch or truncated audit"));
        } catch(java.io.IOException|RuntimeException e) { return new AuditVerification(false,events.size(),null,"Checkpoint verification failed"); }
    }
    private String signature(String text) {
        try { Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8))); }
        catch(GeneralSecurityException e) { throw new IllegalStateException("HMAC unavailable",e); }
    }
    private static String hash(long sequence,UUID runId,String type,Instant time,Map<String,Object> payload,String prev) {
        return Json.hash(Map.of("sequence",sequence,"runId",runId.toString(),"type",type,"time",time.toString(),"payload",payload,"prev",prev));
    }
}
