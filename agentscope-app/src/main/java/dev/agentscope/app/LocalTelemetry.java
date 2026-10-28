package dev.agentscope.app;

import dev.agentscope.common.Json;
import io.opentelemetry.api.trace.*;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.*;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.common.CompletableResultCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import jakarta.annotation.PreDestroy;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/** Minimal asynchronous local spans. No prompts, arguments, results or credentials. */
@Component
public final class LocalTelemetry {
    private final SdkTracerProvider provider;
    public LocalTelemetry(@Value("${agentscope.runtime-dir}") String runtime) {
        Path file=Path.of(runtime).resolve("tool-spans.ndjson");
        SpanExporter exporter=new SpanExporter(){
            public CompletableResultCode export(Collection<SpanData> spans){
                try {
                    Files.createDirectories(file.getParent());StringBuilder lines=new StringBuilder();
                    for(var span:spans){Map<String,Object> attributes=new TreeMap<>();span.getAttributes().forEach((key,value)->attributes.put(key.getKey(),value));lines.append(Json.write(Map.of("name",span.getName(),"traceId",span.getTraceId(),"spanId",span.getSpanId(),"startEpochNanos",span.getStartEpochNanos(),"durationNanos",span.getEndEpochNanos()-span.getStartEpochNanos(),"attributes",attributes))).append('\n');}
                    Files.writeString(file,lines,StandardOpenOption.CREATE,StandardOpenOption.APPEND);return CompletableResultCode.ofSuccess();
                }catch(java.io.IOException failure){return CompletableResultCode.ofFailure();}
            }
            public CompletableResultCode flush(){return CompletableResultCode.ofSuccess();}
            public CompletableResultCode shutdown(){return CompletableResultCode.ofSuccess();}
        };
        provider=SdkTracerProvider.builder().addSpanProcessor(BatchSpanProcessor.builder(exporter).setScheduleDelay(Duration.ofMillis(500)).build()).build();
    }
    public Span start(UUID run,String tool) {return provider.get("dev.agentscope").spanBuilder("agentscope.tool").setAttribute("run.id",run.toString()).setAttribute("tool",tool).startSpan();}
    @PreDestroy public void close(){provider.close();}
}
