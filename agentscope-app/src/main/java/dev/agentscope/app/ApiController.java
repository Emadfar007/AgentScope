package dev.agentscope.app;

import dev.agentscope.common.Contracts.*;
import dev.agentscope.analysis.OpaPolicyEvaluator;
import dev.agentscope.app.RunRepository.RunView;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.context.ConfigurableApplicationContext;
import java.security.Principal;
import java.util.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final RunService runs;
    private final RunEvents events;
    private final OpenRouterAgent live;
    private final OpaPolicyEvaluator policy;
    private final EvaluationService evaluation;
    private final ConfigurableApplicationContext context;
    public ApiController(RunService runs,RunEvents events,OpenRouterAgent live,OpaPolicyEvaluator policy,EvaluationService evaluation,ConfigurableApplicationContext context) {this.runs=runs;this.events=events;this.live=live;this.policy=policy;this.evaluation=evaluation;this.context=context;}
    @GetMapping("/auth") Map<String,Object> auth(Authentication auth,CsrfToken token) {
        boolean signed=auth!=null&&auth.isAuthenticated()&&!(auth instanceof AnonymousAuthenticationToken);
        return Map.of("authenticated",signed,"username",signed?auth.getName():"","csrfToken",token.getToken(),"csrfHeader",token.getHeaderName());
    }
    @GetMapping("/system") Map<String,Object> system() {
        return Map.of("liveAvailable",live.available(),"provider","OpenRouter","model",live.model(),"policyAvailable",policy.available(),"tools",runs.tools(),"versions",Map.of("Java","21","Spring Boot","4.1.2","Spring AI","2.0.2","MCP SDK","2.0.1","PostgreSQL","16.15","OPA","1.21.4"));
    }
    @GetMapping("/runs") List<RunView> runs(Principal user) {return runs.list(user.getName());}
    public record NewRun(String instruction,String mode,String scenario) {}
    @PostMapping("/runs") RunView create(Principal user,@RequestBody NewRun request) {return runs.create(user.getName(),request.instruction(),Objects.requireNonNullElse(request.mode(),"SCRIPTED"),Objects.requireNonNullElse(request.scenario(),"complaint-summary"));}
    @GetMapping("/runs/{id}") RunView get(Principal user,@PathVariable UUID id) {return runs.get(id,user.getName());}
    @PutMapping("/runs/{id}/contract") RunView contract(Principal user,@PathVariable UUID id,@RequestBody IntentContract contract) {return runs.updateContract(id,user.getName(),contract);}
    @PostMapping("/runs/{id}/confirm") RunView confirm(Principal user,@PathVariable UUID id) {return runs.confirm(id,user.getName());}
    @PostMapping("/runs/{id}/start") RunView start(Principal user,@PathVariable UUID id) {return runs.start(id,user.getName());}
    @PostMapping("/runs/{id}/stop") Map<String,Object> stop(Principal user,@PathVariable UUID id) {runs.stop(id,user.getName());return Map.of("stopped",true);}
    @GetMapping("/runs/{id}/calls") List<RunRepository.CallView> calls(Principal user,@PathVariable UUID id) {return runs.calls(id,user.getName());}
    @GetMapping("/runs/{id}/graph") RunGraph graph(Principal user,@PathVariable UUID id) {return runs.graph(id,user.getName());}
    @GetMapping("/runs/{id}/approvals") List<ApprovalRequest> approvals(Principal user,@PathVariable UUID id) {return runs.approvals(id,user.getName());}
    public record ApprovalAnswer(boolean approve) {}
    @PostMapping("/runs/{id}/approvals/{approval}") ExecutionResult resolve(Principal user,@PathVariable UUID id,@PathVariable UUID approval,@RequestBody ApprovalAnswer answer) {return runs.resolve(id,approval,user.getName(),answer.approve());}
    @GetMapping("/runs/{id}/audit") List<AuditEvent> audit(Principal user,@PathVariable UUID id) {return runs.audit(id,user.getName());}
    @GetMapping("/runs/{id}/audit/verify") AuditVerification verify(Principal user,@PathVariable UUID id) {return runs.verify(id,user.getName());}
    @GetMapping(value="/runs/{id}/events",produces="text/event-stream") SseEmitter events(Principal user,@PathVariable UUID id) {runs.get(id,user.getName());return events.subscribe(id);}
    @GetMapping("/evaluation") Map<String,Object> evaluation(Principal user) {return evaluation.latest(user.getName());}
    @PostMapping("/evaluation") Map<String,Object> evaluate(Principal user) {return evaluation.run(user.getName());}
    @PostMapping("/system/shutdown") Map<String,Object> shutdown() {
        events.closeAll();
        Thread.ofPlatform().daemon(false).start(()->{try{Thread.sleep(150);}catch(InterruptedException interrupted){Thread.currentThread().interrupt();}context.close();});
        return Map.of("stopping",true);
    }
}
