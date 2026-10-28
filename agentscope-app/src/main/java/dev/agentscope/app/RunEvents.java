package dev.agentscope.app;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.*;
import java.util.concurrent.*;

@Component
public class RunEvents {
    private final Map<UUID,CopyOnWriteArrayList<SseEmitter>> listeners=new ConcurrentHashMap<>();
    public SseEmitter subscribe(UUID run) {
        var emitter=new SseEmitter(1800000L);
        listeners.computeIfAbsent(run,k->new CopyOnWriteArrayList<>()).add(emitter);
        Runnable remove=()->listeners.getOrDefault(run,new CopyOnWriteArrayList<>()).remove(emitter);
        emitter.onCompletion(remove);emitter.onTimeout(remove);emitter.onError(e->remove.run());
        try { emitter.send(SseEmitter.event().name("update").data(Map.of("runId",run.toString()))); }
        catch(java.io.IOException e) { remove.run();emitter.complete(); }
        return emitter;
    }
    public void publish(UUID run) {
        for(var emitter:listeners.getOrDefault(run,new CopyOnWriteArrayList<>())) {
            try { emitter.send(SseEmitter.event().name("update").data(Map.of("runId",run.toString()))); }
            catch(java.io.IOException|IllegalStateException e) { listeners.get(run).remove(emitter);emitter.complete(); }
        }
    }
    public void closeAll() {listeners.values().forEach(list->list.forEach(SseEmitter::complete));listeners.clear();}
}
