package dev.agentscope.analysis;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.common.Ports.PolicyEvaluator;
import dev.agentscope.common.Json;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

/** Native localhost OPA integration. Unavailable and malformed policy responses deny execution. */
public final class OpaPolicyEvaluator implements PolicyEvaluator {
    private final URI endpoint; private final HttpClient client;
    public OpaPolicyEvaluator(URI baseUri) { this(baseUri,HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()); }
    public OpaPolicyEvaluator(URI baseUri,HttpClient client) {
        this.endpoint=URI.create(baseUri.toString().replaceAll("/+$","")+(baseUri.getPath().contains("/v1/data/")?"":"/v1/data/agentscope/decision"));
        this.client=Objects.requireNonNull(client);
    }
    @Override public PolicyResult evaluate(PolicyInput input) {
        final Map<String,Object> facts;
        try { facts=PolicyFacts.input(input); }
        catch(IllegalArgumentException invalid) { return denied("INVALID_RESOURCE_OR_DESTINATION","A resource path or recipient is malformed."); }
        try {
            HttpRequest request=HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(3)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(Json.write(Map.of("input",facts)))).build();
            HttpResponse<String> response=client.send(request,HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()!=200)return denied("POLICY_UNAVAILABLE","The policy service could not evaluate this action.");
            Map<String,Object> body=Json.object(response.body());
            if(!(body.get("result") instanceof Map<?,?> result)||!(result.get("allowed") instanceof Boolean allowed)||!(result.get("reasons") instanceof List<?> rows))return denied("POLICY_INVALID_RESPONSE","The policy service returned an incomplete decision.");
            List<Reason> reasons=new ArrayList<>();
            for(Object row:rows) {
                if(!(row instanceof Map<?,?> reason)||!(reason.get("code") instanceof String code)||!(reason.get("message") instanceof String message))return denied("POLICY_INVALID_RESPONSE","The policy service returned invalid decision evidence.");
                reasons.add(Reason.of(code,message));
            }
            if(!allowed&&reasons.isEmpty())reasons.add(Reason.of("POLICY_DENIED","The policy service denied this action."));
            if(allowed&&!reasons.isEmpty())return denied("POLICY_INVALID_RESPONSE","The policy service returned a conflicting decision.");
            return new PolicyResult(allowed,reasons,result.get("version") instanceof String version?version:"agentscope-v1");
        } catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); return denied("POLICY_UNAVAILABLE","Policy evaluation was interrupted."); }
        catch(java.io.IOException|RuntimeException failure) { return denied("POLICY_UNAVAILABLE","The policy service is unavailable or its response is invalid."); }
    }
    public boolean available() {
        try { URI health=URI.create(endpoint.getScheme()+"://"+endpoint.getAuthority()+"/health"); return client.send(HttpRequest.newBuilder(health).timeout(Duration.ofSeconds(2)).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode()==200; }
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();return false;}
        catch(java.io.IOException|RuntimeException failure){return false;}
    }
    private static PolicyResult denied(String code,String message) { return new PolicyResult(false,List.of(Reason.of(code,message)),"unavailable"); }
}
