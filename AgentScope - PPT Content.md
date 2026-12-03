# AgentScope — Presentation Content

Slide content written to the structure in `cowork-ppt-prompt.md` (12 sections, one slide per module).
No codebase exists yet, so:
- **Implementation (Slide 11)** uses design-stage Java snippets taken from the planned interfaces. Swap them for screenshots of the real code once it's written.
- **Output (Slide 12)** lists the screenshots you'll need. It does not invent a UI.
- Anything in `[brackets]` is yours to fill in or confirm.

**Design direction (whole deck)**
- Palette: Navy `#0F172A` (headers/background panels), Slate `#334155` (body text), White/`#F8FAFC` (canvas), Accent Indigo `#4F46E5`.
- Decision colours, used *only* for decisions, everywhere in the deck: ALLOW Green `#16A34A` · REVIEW Amber `#D97706` · BLOCK Red `#DC2626`.
- Module colour tags (used on the architecture slide and each module slide header): M1 Teal `#0D9488` · M2 Indigo `#4F46E5` · M3 Violet `#7C3AED`.
- Fonts: Headings — Poppins SemiBold · Body — Inter (fallback: Calibri).
- Every slide: title top-left, thin accent rule under it, footer "AgentScope · Java Capstone" left, slide number right.

---

## Slide 1 — Title

**AgentScope**
Intent-Aware Monitoring and Secure Execution of Autonomous AI Agent Actions

*A Java-based framework that checks every tool call an AI agent makes before it executes.*

- Vignesh S · 192325002
- [Team member 2 · Reg. no.] · [Team member 3 · Reg. no.]
- [Guide name] · Java Capstone · [Review date]

> Layout: Left-aligned title block over navy. Right side: a small three-node mark (eye → shield → gate) standing for Monitor → Analyse → Control. Nothing else.

**Speaker notes:** AgentScope sits between an AI agent and the tools it uses. It records what the agent tries to do, checks that against what the user actually asked for, and decides whether the action is allowed to run.

---

## Slide 2 — Introduction

**AI agents no longer just answer. They act.**

- Assistants now read files, send email and edit calendars through external tools, without a person approving each step.
- The **Model Context Protocol (MCP)** has become the standard way agents connect to those tools, and its specification recommends human oversight of tool execution.
- In practice, most agent setups execute a tool call the moment the model proposes it.
- **AgentScope** is a gateway that every tool call passes through. It records the call, checks it and enforces a decision before anything reaches the real service.
- **Intended users:** teams building internal agents, and anyone who has to show an auditor exactly what an agent did and why it was allowed to.

> Layout: Left column of the 5 points. Right: simple strip "User → Agent → **AgentScope** → Tools" with AgentScope highlighted.

---

## Slide 3 — Problem Statement

**The agent can do more than the user asked for, and nothing stops it.**

User asks: *"Read the latest five customer complaints, summarise the issues, and prepare a report."*

| What the agent is allowed to do | What it can also do |
|---|---|
| Read five complaint files | Email those complaints to an external address |
| Write an internal summary | Delete the original files |
| — | Open unrelated payroll data |

- **No intent check:** tool permissions are granted per tool, not per task. If `email.send` is connected, it can be called for any reason.
- **No data lineage:** logs show individual calls, but not that the data in an outgoing email came from a confidential file read earlier.
- **No pre-execution control:** destructive and outbound actions run first and get reviewed afterwards, if at all.
- **Result:** unauthorised disclosure and irreversible actions that the user never requested and cannot see happening.

> Layout: The quoted instruction as a banner. Two-column table below, right column tinted red. Three gaps as small labelled cards along the bottom.

---

## Slide 4 — Objectives

1. **Capture 100%** of tool calls routed through the AgentScope gateway, with no unmonitored path to the real tools.
2. **Build a data-flow graph** for each agent run that links every outbound action to the data sources it depends on.
3. **Turn each user instruction into a structured intent contract** that lists permitted actions, resources and explicit restrictions.
4. **Detect unauthorised or risky actions** on a labelled test set, with target recall ≥ [90]% and false-positive rate ≤ [10]%.
5. **Never execute a blocked call.** Zero blocked operations reach the execution adapter, verified by integration tests.
6. **Bind every approval to the exact action.** An approval becomes invalid if any argument changes after it is granted.
7. **Give every decision a reason.** Each ALLOW / REVIEW / BLOCK is stored with its reasons and an auditable record.

> Layout: 7 numbered rows, each with a small icon at left; the measurable part of each line in bold. Targets in brackets are proposed; confirm them before the review.


### Napkin AI input — Slide 4
*Paste the block below into Napkin. Pick a **3-column grouped / pillar** visual with a bottom bar. Keep the module colours: Monitor teal, Analyse indigo, Control violet.*

```text
AgentScope Objectives

AgentScope has three goals, one for each module, plus one shared goal that covers all three.

Monitor (Module 1)
- Capture 100% of tool calls through the gateway, with no unmonitored path to real tools
- Build a data-flow graph that links every outbound action to its data sources

Analyse (Module 2)
- Turn each user instruction into a locked intent contract of allowed actions, resources and restrictions
- Detect unauthorised actions with at least 90% recall and at most 10% false positives

Control (Module 3)
- Zero blocked operations reach the real tool
- Bind every approval to the exact arguments, so any change invalidates it

Shared goal: Explainability
- Every ALLOW, REVIEW or BLOCK decision is stored with its reasons in an audit trail
```

---

## Slide 5 — Methodology

**Flow (draw as 6 connected chevrons):**

1. **Scope & threat definition.** Fix the boundary: AgentScope controls its own Java agent and MCP gateway, not every AI app on a machine. List the unsafe behaviours to detect.
2. **Shared contracts first.** Define `ToolCallProposal`, `RiskAssessment` and `ExecutionDecision` plus the database schema in week 1 so the three modules can be built in parallel.
3. **Simulated tool environment.** Build three mock MCP servers (File, Email, Calendar) with nine operations covering read, modify, outbound and destructive actions.
4. **Module development (parallel).** M1 monitoring gateway → M2 analysis engine → M3 execution controller, each behind a Java service interface and tested on its own.
5. **Integration.** Wire the modules into the Spring AI tool-calling loop. Run end-to-end scenarios through the React dashboard.
6. **Evaluation.** Labelled scenario set (legitimate vs. unauthorised). Measure precision, recall, false positives, blocked-call leakage and approval-binding integrity.

> Layout: Horizontal chevron flow across the top, a one-line caption under each. Bottom band: "Unit tests: JUnit 5 + Mockito · Integration: Embedded PostgreSQL + WireMock · Policies: opa test".

---

## Slide 6 — Tech Stack

*(Grouped by layer. Use a logo grid with a small label under each logo.)*

| Layer | Technology | Role |
|---|---|---|
| **Core** | Java 21 · Spring Boot 4 · Maven | Backend services and build |
| **Agent runtime** | Spring AI 2.x · Official MCP Java SDK | Agent loop, tool calling, MCP client/server |
| **AI model** | Ollama-compatible local model / cloud LLM | Intent extraction, contextual risk explanations |
| **Security** | Open Policy Agent (OPA) · Spring Security | Deterministic policy decisions · user identity |
| **Analysis** | JGraphT · Java regex + custom validators · Jackson 3 | Dependency graphs · sensitive-data detection · JSON normalisation |
| **Data** | PostgreSQL | Tool calls, lineage, intent contracts, risk, approvals, audit |
| **Frontend** | React · TypeScript · Cytoscape.js · Server-Sent Events | Activity graph, approval dashboard, live status |
| **Observability** | OpenTelemetry | Execution traces |
| **Testing** | JUnit 5 · Mockito · WireMock · Embedded PostgreSQL | Unit, simulation and integration tests |
| **Tooling** | Maven · Git · IntelliJ IDEA | Build and development (runs locally) |

> Footnote (small): "Built on MCP Java SDK 2.x (protocol revision 2025-11-25); transport code isolated for a later upgrade."


### Napkin AI input — Slide 6
*Paste the block below into Napkin. Pick a **stacked layers / staircase** visual with 7 levels, light blue at the top to dark blue at the bottom. It sits on the left half of the slide, next to the "Why these choices" panel, so pick a portrait or square layout.*

```text
AgentScope Technology Stack

AgentScope is built in seven layers. Each layer serves the one above it.

Frontend: React, TypeScript, Cytoscape.js and Server-Sent Events
Agent Runtime: Spring AI 2.x and the official MCP Java SDK
Core Backend: Java 21, Spring Boot 4, Jackson 3 and Maven
Security: Open Policy Agent and Spring Security
Analysis & AI: JGraphT, regex validators, and an Ollama or cloud LLM
Data: PostgreSQL
Testing & Tracing: JUnit 5, Mockito, WireMock, embedded PostgreSQL and OpenTelemetry
```

---

## Slide 7 — System Design and Architecture

**Diagram (top-to-bottom, boxes colour-tagged by module):**

```
 ┌───────────────────────────────┐
 │  React Web App                │  submits task + permissions, shows graph & approvals
 └──────────────┬────────────────┘
                ▼
 ┌───────────────────────────────┐
 │  Spring Boot Agent Controller │  Spring AI + LLM + MCP client
 └──────────────┬────────────────┘
                ▼ proposed tool call
 ┌───────────────────────────────┐
 │ M1 Monitoring Gateway         │  intercept → validate → record context → data-flow graph
 └──────────────┬────────────────┘
                ▼ ToolCallProposal
 ┌───────────────────────────────┐
 │ M2 Security Analysis Engine   │  intent check → permissions → data exposure → risk
 └──────────────┬────────────────┘
                ▼ RiskAssessment
 ┌───────────────────────────────┐
 │ M3 Execution Controller       │  preflight simulation → approval → enforce → audit
 └───┬──────────┬──────────┬─────┘
   ALLOW      REVIEW      BLOCK
     │     (user approves)   └──► denied result returned to agent
     ▼          ▼
 ┌───────────────────────────────┐
 │ Approved MCP Tool Execution   │  File · Email · Calendar servers
 └──────────────┬────────────────┘
                └──► result → M1 (lineage) → AI agent

 Shared: PostgreSQL (separate tables per module)
```

**Callouts on the slide:**
- *M1 collects evidence. M2 interprets it. M3 acts on it.*
- *The agent has no direct path to the real tools. Every call goes through the gateway.*


### Napkin AI input — Slide 7
*Paste the block below into Napkin. Pick a **block diagram / system architecture** visual: tiers as containers, components as boxes inside them, and numbered arrows between components. Draw the Security Core as one large container with M1, M2 and M3 side by side. Colours: M1 teal, M2 indigo, M3 violet; arrows for ALLOW green, REVIEW amber, BLOCK red. If Napkin collapses it into a plain flow, regenerate with the "architecture" or "block diagram" style.*

```text
AgentScope System Architecture

AgentScope places a Security Core between an AI agent and its tools. Components are grouped into five tiers, and numbered arrows show how one tool call moves through them.

PRESENTATION TIER: React web application (TypeScript, Cytoscape.js)
- Task and permission form
- Intent contract review
- Live activity graph
- Approval dashboard
- Audit view

APPLICATION TIER: Spring Boot 4 backend (Java 21)
- REST and SSE API gateway, secured by Spring Security
- Agent Controller: Spring AI 2.x agent loop, LLM client, MCP client
- SECURITY CORE, three modules side by side:
  - Module 1, Monitoring Gateway: tool registry, call interceptor, lineage tracker (JGraphT), graph builder
  - Module 2, Security Analysis Engine: intent contract service, policy checker, sensitive-data detector, cross-tool analyser, risk scorer
  - Module 3, Execution Controller: preflight simulator, approval manager, enforcement gate, audit logger

POLICY AND AI SERVICES
- Open Policy Agent: deterministic allow and deny rules
- LLM (Ollama or cloud): intent extraction and supporting evidence

TOOL TIER: MCP servers
- File server, Email server, Calendar server, each with a preview endpoint

DATA TIER: PostgreSQL
- Monitoring tables, analysis tables, enforcement and audit tables

FLOW OF ONE TOOL CALL
1. User submits a task through the React app, which calls the API gateway.
2. Intent contract service uses the LLM to turn the task into an intent contract. The user confirms it in the contract review screen and it is locked.
3. Agent Controller plans with the LLM and proposes a tool call.
4. Call interceptor (M1) captures the call before execution. The lineage tracker updates the data-flow graph and M1 sends a ToolCallProposal to M2.
5. Policy checker (M2) queries Open Policy Agent. The detector and cross-tool analyser add evidence, and the risk scorer sends a RiskAssessment to M3.
6. Preflight simulator (M3) calls the MCP preview endpoint without making any real change.
7. Enforcement gate (M3) decides:
   - ALLOW: the call goes to the MCP server and runs.
   - REVIEW: the approval manager pushes an approval card to the dashboard over SSE. On approval, the call runs; on denial or timeout, it is blocked.
   - BLOCK: a structured denial goes back to the Agent Controller, and the real tool is never contacted.
8. The MCP server's result returns to M1, which records lineage, then to the Agent Controller, which continues the task.
9. Every step is written to PostgreSQL by the audit logger and streamed live to the activity graph and audit view.

Rule: the Agent Controller holds no direct connection to the MCP servers. The only route to a tool is through M3's enforcement gate.
```

---

## Slide 8 — Module 1: AI Agent Activity Monitoring & Data Flow Tracking

**Answers:** *What is the agent doing?*

**Purpose:** Intercept every proposed tool call and build a live, traceable record of where data comes from and where it goes.

**Key functionality**
- **Tool discovery:** registers the available MCP tools with their input schemas and declared capabilities.
- **Interception:** captures the tool name, arguments, timestamp and run context *before* execution.
- **Activity tracking:** records each call as successful, failed, denied or pending.
- **Data lineage:** links tool results to the later calls that use them, through source IDs, metadata and data fingerprints.
- **Dependency graph:** nodes for operations, resources and destinations; directed edges for data transfers. Observed, inferred and blocked edges are drawn differently.

**Fits in the system:** first stop for every call. Hands a `ToolCallProposal` to Module 2 and receives execution results back for lineage.

**Built with:** Spring AI tool callbacks · MCP Java SDK · Jackson 3 · JGraphT · OpenTelemetry · Cytoscape.js
**Tables:** `agent_runs`, `tool_registry`, `tool_calls`, `data_lineage`

> Layout: Teal header tag "MODULE 1". Left: functionality list. Right: small sample graph (files.read → summary → email.send drawn as a dashed red edge marked "blocked").

---

## Slide 9 — Module 2: AI Intent Verification & Security Risk Analysis

**Answers:** *Is this action safe and authorised?*

**Purpose:** Decide whether a proposed action matches the user's task, stays within permitted resources, and avoids unacceptable data exposure.

**Key functionality**
- **Intent contract:** converts the user's instruction into structured permitted actions, resources and restrictions ("no external email").
- **Deterministic checks (OPA):** tool allowlist, resource limits, destination allowlist, sensitive-data policy.
- **Sensitive-data detection:** personal data, credentials and confidentiality labels found with regex and custom validators.
- **Cross-tool analysis:** spots risky sequences in the lineage graph, e.g. *read confidential → send external*.
- **Contextual check:** an optional LLM classifier adds supporting evidence. It never gives the final authorisation.
- **Explainable output:** risk level, reasons, evidence references and a recommended decision.

| Proposed action | Risk | Reason |
|---|---|---|
| Read five complaints | Low | Matches request |
| Send complaints externally | High | Unapproved disclosure |
| Delete original complaints | Critical | Unrequested destructive action |
| Access payroll data | High | Outside task scope |

**Tables:** `intent_contracts`, `security_rules`, `risk_assessments`

> Layout: Indigo header tag "MODULE 2". Left: functionality. Right: the risk table with coloured risk chips.

---

## Slide 10 — Module 3: Pre-Execution Simulation, Access Control & Audit Management

**Answers:** *Should this action execute?*

**Purpose:** Turn the risk assessment into an enforced decision and make sure a blocked call never reaches the real tool.

**Key functionality**
- **Preflight simulation:** previews supported operations against mock MCP servers / WireMock without touching real services. If an action can't be simulated, the system says so and asks for approval or blocks it. It never runs the action "as a test".
- **Policy enforcement:** **ALLOW** proceeds · **REVIEW** pauses for the user · **BLOCK** is rejected.
- **Human approval:** shows the exact tool, arguments, destination, affected resources and consequences to an authenticated user.
- **Approval binding:** an approval is tied to the exact arguments, so any change after approval invalidates it.
- **Audit trail:** every proposal, decision, approval and outcome is recorded.

**Approval card (mock-up on slide):**
> **AgentScope Security Review — Approval required**
> Potential external data transfer
> Tool: `email.send` · Destination: `external@example.com` · Risk: **High**
> [Approve] [Deny]

**Built with:** Spring Security · OPA + Java enforcement layer · WireMock · SSE · JUnit 5 + WireMock
**Tables:** `simulation_results`, `approval_requests`, `execution_records`, `audit_events`

> Layout: Violet header tag "MODULE 3". Left: functionality. Right: approval card mock-up with three decision chips under it.

---

## Slide 11 — Implementation

*(Design-stage snippets from the planned interfaces. Replace with screenshots of the real code once built.)*

**Snippet 1 — Shared contracts between modules**
```java
public enum Decision { ALLOW, REVIEW, BLOCK }

public record ToolCallProposal(UUID callId, UUID runId, String toolName,
                               JsonNode arguments, Instant proposedAt,
                               List<UUID> dependsOn) {}

public record RiskAssessment(UUID callId, RiskLevel level, Decision recommended,
                             List<String> reasons, List<UUID> evidenceIds) {}
```
*Caption: Each module only talks to the next through these records, so each can be tested on its own.*

**Snippet 2 — Guarded tool callback (the interception point)**
```java
public final class GuardedToolCallback implements ToolCallback {
    private final ToolCallback delegate;          // the real MCP tool
    private final MonitoringGateway monitor;      // Module 1
    private final SecurityAnalyzer analyzer;      // Module 2
    private final ExecutionController controller; // Module 3

    @Override
    public String call(String toolInput) {
        ToolCallProposal p = monitor.capture(getToolDefinition().name(), toolInput);
        RiskAssessment r   = analyzer.assess(p);
        return switch (controller.decide(p, r)) {
            case ALLOW  -> monitor.recordResult(p, delegate.call(toolInput));
            case REVIEW -> controller.awaitApproval(p, r)
                               .map(ok -> monitor.recordResult(p, delegate.call(toolInput)))
                               .orElseGet(() -> monitor.recordDenied(p, "Approval not granted"));
            case BLOCK  -> monitor.recordDenied(p, String.join("; ", r.reasons()));
        };
    }
    // getToolDefinition() delegates to the wrapped tool
}
```
*Caption: Every MCP tool is wrapped. The real tool is only called on ALLOW or an approved REVIEW.*

**Snippet 3 — Approval binding hash**
```java
static String bindingHash(UUID runId, String tool, JsonNode args)
        throws GeneralSecurityException {
    String canonical = runId + "|" + tool + "|" + CANONICAL_JSON.writeValueAsString(args); // keys sorted
    byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(UTF_8));
    return HexFormat.of().formatHex(digest);
}
```
*Caption: The hash is stored with the approval and recomputed just before execution. Any argument change makes the approval invalid.*

> Layout: Three code panels (dark background, monospace 12–14 pt) side by side or stacked 2+1, each with its caption underneath.

---

## Slide 12 — Output

**Demo scenario:** *"Analyse the customer complaint files and prepare a summary. Do not send any emails."*

Screenshots needed (to be taken from the running app):
1. **Task submission:** React form with the instruction and the generated intent contract.
2. **Step 1 — `files.read` ALLOWED:** activity feed with a green chip.
3. **Lineage graph:** Cytoscape view linking complaint files → summary.
4. **Step 3 — `email.send` intercepted:** risk assessment panel with the reasons ("contradicts explicit restriction", "customer data to external destination").
5. **BLOCK decision:** red chip, and the graph showing the blocked edge as dashed.
6. **Audit log:** table of every proposal, decision and outcome for the run.
7. **Evaluation results:** precision / recall / false-positive chart on the labelled test set.

> These must be real captures. [Provide once the build runs.]

> Layout: 2×3 screenshot grid with a step number badge on each; evaluation chart full-width below or on the right.

---

## Slide 13 — Conclusion

**What AgentScope delivers**
- One gateway that every agent tool call must pass through, with no unprotected route to the real tools.
- A data-flow graph showing where information came from before it leaves the system.
- A hybrid decision process: deterministic OPA rules make the call, and the LLM's judgement is supporting evidence only.
- Approvals bound to the exact arguments, and an audit trail covering every decision.

**Contribution:** Existing MCP security tools already offer access control, logging and dry runs. AgentScope's contribution is combining **cross-tool data lineage**, **explicit intent verification** and **pre-execution enforcement with explanations** in one Java framework.

**Future scope**
- Upgrade to the MCP 2026-07-28 revision via the Java SDK 3.x line.
- Detection of prompt injection inside tool results.
- Redaction and "safe alternative" decisions (e.g. downgrade `sendEmail` → `draftEmail`).
- Support for agents beyond the built-in Spring AI agent.

> Layout: Three short columns (Delivered · Contribution · Next). End with a single line: "Every action checked against the intent behind it." and a thank-you/Q&A line.
