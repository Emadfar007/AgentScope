package dev.agentscope.app;

import dev.agentscope.common.*;
import dev.agentscope.common.Contracts.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.*;

@Repository
public class RunRepository {
    public record RunView(UUID id,String instruction,String mode,String scenario,String status,Instant createdAt,IntentContract contract,String summary,String error) {}
    public record CallView(UUID callId,ToolId toolId,Map<String,Object> arguments,String status,String decision,String riskLevel,List<Reason> reasons,Instant proposedAt,String resultSummary) {}
    private final JdbcTemplate jdbc;
    public RunRepository(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void recoverInterrupted() {
        jdbc.update("update agent_runs set status='INTERRUPTED',error_message='Application restarted. Create a new run to continue safely.' where status in ('RUNNING','WAITING_APPROVAL')");
        jdbc.update("update approval_requests set status='EXPIRED' where status='PENDING'");
        jdbc.update("update tool_calls set status='UNKNOWN',result_summary='Interrupted before outcome reconciliation' where status in ('EXECUTING','REVIEW','PENDING')");
    }
    public RunView create(String owner,String instruction,String mode,String scenario,IntentContract contract) {
        contract=safeContract(contract);
        Instant now=Instant.now();
        jdbc.update("insert into agent_runs(id,owner_name,instruction,mode,scenario,status,created_at,contract_json) values (?,?,?,?,?,'DRAFT',?,?::jsonb)",contract.runId(),owner,Redaction.text(instruction),mode,scenario,Timestamp.from(now),Json.write(contract));
        jdbc.update("insert into intent_contracts(run_id,contract_json) values (?,?::jsonb)",contract.runId(),Json.write(contract));
        return get(contract.runId(),owner);
    }
    public List<RunView> list(String owner) { return jdbc.query("select * from agent_runs where owner_name=? order by created_at desc",(r,n)->row(r),owner); }
    public RunView get(UUID id,String owner) {
        return jdbc.query("select * from agent_runs where id=? and owner_name=?",(r,n)->row(r),id,owner).stream().findFirst().orElseThrow(()->new NoSuchElementException("Run not found"));
    }
    private RunView row(java.sql.ResultSet r) throws java.sql.SQLException {
        return new RunView(r.getObject("id",UUID.class),r.getString("instruction"),r.getString("mode"),r.getString("scenario"),r.getString("status"),r.getTimestamp("created_at").toInstant(),Json.MAPPER.readValue(r.getString("contract_json"),IntentContract.class),r.getString("summary"),r.getString("error_message"));
    }
    public void contract(UUID id,IntentContract contract) {
        contract=safeContract(contract);
        jdbc.update("update agent_runs set contract_json=?::jsonb,status=? where id=?",Json.write(contract),contract.confirmedByUser()?"READY":"DRAFT",id);
        jdbc.update("update intent_contracts set contract_json=?::jsonb,locked_at=? where run_id=?",Json.write(contract),contract.lockedAt()==null?null:Timestamp.from(contract.lockedAt()),id);
    }
    public boolean start(UUID id) { return jdbc.update("update agent_runs set status='RUNNING',error_message=null where id=? and status='READY'",id)==1; }
    public void status(UUID id,String status) { jdbc.update("update agent_runs set status=? where id=?",status,id); }
    public void finish(UUID id,String status,String summary,String error) { jdbc.update("update agent_runs set status=?,summary=?,error_message=? where id=?",status,Redaction.text(summary),error,id); }
    public void proposal(ToolCallProposal p,RiskAssessment risk) {
        jdbc.update("insert into tool_calls(call_id,run_id,tool_key,proposed_at,arguments_redacted,status,decision,risk_level,reasons) values (?,?,?,?,?::jsonb,'PENDING',?,?,?::jsonb)",p.callId(),p.runId(),p.toolId().key(),Timestamp.from(p.proposedAt()),Json.write(Redaction.map(p.arguments())),risk.recommendedDecision().name(),risk.riskLevel().name(),Json.write(risk.reasons()));
        jdbc.update("insert into risk_assessments(call_id,assessment) values (?,?::jsonb)",p.callId(),Json.write(risk));
    }
    public void outcome(ToolCallProposal p,ExecutionResult result,ResultInspection inspection) {
        String summary=Redaction.text(result.message());
        jdbc.update("update tool_calls set status=?,decision=?,result_summary=? where call_id=?",result.status().name(),result.decision().name(),summary,p.callId());
        jdbc.update("insert into execution_records(call_id,outcome) values (?,?::jsonb) on conflict(call_id) do update set outcome=excluded.outcome,recorded_at=now()",p.callId(),Json.write(Map.of("status",result.status().name(),"decision",result.decision().name(),"message",summary)));
        if(inspection!=null) for(var finding:inspection.findings()) jdbc.update("insert into sensitive_findings(run_id,call_id,finding) values (?,?,?::jsonb)",p.runId(),p.callId(),Json.write(finding));
    }
    public void approval(ApprovalRequest a) {
        jdbc.update("insert into approval_requests(id,run_id,call_id,binding_hash,expires_at,status) values (?,?,?,?,?,?) on conflict(id) do update set status=excluded.status,used_at=case when excluded.status='CONSUMED' then coalesce(approval_requests.used_at,now()) else approval_requests.used_at end",a.id(),a.runId(),a.callId(),a.bindingHash(),Timestamp.from(a.expiresAt()),a.status());
        jdbc.update("insert into simulation_results(call_id,preview_redacted) values (?,?::jsonb) on conflict(call_id) do nothing",a.callId(),Json.write(Redaction.map(Map.of("summary","[preview content omitted]","resources",a.preview().resources(),"destinations",a.preview().destinations(),"stateVersion",a.preview().stateVersion(),"effectHash",a.preview().effectHash(),"available",a.preview().available()))));
    }
    public List<CallView> calls(UUID id) {
        return jdbc.query("select * from tool_calls where run_id=? order by proposed_at",(r,n)->new CallView(r.getObject("call_id",UUID.class),ToolId.fromKey(r.getString("tool_key")),Json.object(r.getString("arguments_redacted")),r.getString("status"),r.getString("decision"),r.getString("risk_level"),Arrays.asList(Json.MAPPER.readValue(r.getString("reasons"),Reason[].class)),r.getTimestamp("proposed_at").toInstant(),r.getString("result_summary")),id);
    }
    public void graph(UUID id,RunGraph graph) {
        jdbc.update("insert into run_graphs(run_id,graph_json) values (?,?::jsonb) on conflict(run_id) do update set graph_json=excluded.graph_json",id,Json.write(graph));
        for(var edge:graph.edges()) jdbc.update("insert into data_lineage(run_id,edge_id,edge_data) values (?,?,?::jsonb) on conflict(run_id,edge_id) do update set edge_data=excluded.edge_data",id,edge.id(),Json.write(edge));
    }
    public RunGraph storedGraph(UUID id) {return jdbc.query("select graph_json from run_graphs where run_id=?",(r,n)->Json.MAPPER.readValue(r.getString(1),RunGraph.class),id).stream().findFirst().orElse(new RunGraph(List.of(),List.of()));}
    public void evaluation(String owner,Map<String,Object> report) { jdbc.update("insert into evaluation_reports(owner_name,report) values (?,?::jsonb)",owner,Json.write(report)); }
    public Map<String,Object> latestEvaluation(String owner) { return jdbc.query("select report from evaluation_reports where owner_name=? order by id desc limit 1",(r,n)->Json.object(r.getString(1)),owner).stream().findFirst().orElse(Map.of()); }
    private static IntentContract safeContract(IntentContract c) {return new IntentContract(c.runId(),Redaction.text(c.originalInstruction()),c.allowedActions(),c.allowedResources(),c.allowedDestinations(),c.prohibitedActions(),c.allowSensitiveOutbound(),c.confirmedByUser(),c.lockedAt());}
}
