# AgentScope — UI Design Brief for Stitch

Create a cohesive, responsive interface for **AgentScope**, using the pages, features, and states below. This brief describes the existing project as of **2 November 2026**. Improve its visual design, layout, readability, and navigation while preserving its working behavior.

## 1. Product and design goal

AgentScope is a local application that monitors an AI agent's tool calls, evaluates them against a user-confirmed task contract, and allows, blocks, or requests human approval before execution. Operators use it to understand what the agent attempted, why a decision was made, and what actually happened.

The main experience is:

**Sign in → Create a task → Review permissions → Confirm and lock → Start the run → Monitor activity → Approve or deny eligible operations → Inspect results and audit evidence.**

Core features:

- Local sign-in and access to the signed-in user's runs.
- Reproducible scripted demonstrations and live agents using OpenRouter.
- Editable task permissions before confirmation, followed by a locked contract.
- Live run status, tool-call activity, risk levels, and policy explanations.
- Single-operation human approval with an effect preview and expiry countdown.
- Detection of instruction-like content and sensitive data in tool results.
- Blocking of prohibited actions, out-of-scope resources, and unauthorized outbound data.
- A data-lineage graph connecting agent operations, resources, and destinations.
- Ordered audit records with chain/checkpoint verification.
- Scripted security evaluation with metrics and scenario-level results.
- A registry of the nine available MCP tools.

The tool environment uses **synthetic File, Email, and Calendar records**. It does not connect to real email or calendar accounts or provide arbitrary desktop-file access. Live inference runs through OpenRouter; the application itself runs locally. There is no deployment stage or deployment-management interface.

## 2. Page and surface inventory

There are **six main screens**, including sign-in, and **one task-creation dialog**. Several important states belong inside the Run Workspace rather than becoming separate navigation pages.

| Screen or surface | Type | Main purpose |
|---|---|---|
| Sign in | Full screen, outside the application shell | Enter the local workspace |
| All Runs / Your Runs | Main page | Find existing runs and create a task |
| Run Workspace — Activity & Controls | Main page | Review permissions, control execution, and inspect outcomes |
| Audit Trail | Main page linked to the selected run | Inspect chronological evidence and verify integrity |
| Evaluation Lab | Main page | Run and inspect the scripted evaluation suite |
| Tool Registry | Main page | Understand available MCP capabilities |
| New Task | Modal dialog; may become a full-screen form on mobile | Choose execution mode and enter an instruction |
| Task Contract | Panel within Run Workspace | Edit, save, confirm, and inspect task authority |
| Pending Approval | Prominent inline card within Run Workspace | Review and decide on an exact operation |
| Tool-call Details | Expandable activity row | Explain a particular proposal and outcome |
| Data Lineage | Interactive panel within Run Workspace | Show sources, operations, destinations, and blocked proposals |
| Injection Evidence | Run/audit variant | Explain detection and correlate a model proposal with its denial |

## 3. Shared application shell

Use a consistent shell across the five authenticated main pages:

- AgentScope branding and a local-workspace identity.
- Navigation: **All Runs**, **Run Workspace**, **Audit Trail**, **Evaluation Lab**, **Tool Registry**.
- Current-page breadcrumb and clear active navigation state.
- **Refresh workspace** action with a loading state.
- Pending-approval indicator for the **currently selected run**. It opens that run's controls; it is not a global notification inbox.
- Signed-in user identity and **Sign out**.
- Secondary status information for the local application, policy connection, and configured provider/model.
- A dismissible error message region.

The workspace identity is a label, not a working multi-workspace selector. Provider/model information is read-only; backend configuration presence should not be presented as proof of provider availability or account credit.

## 4. Screen specifications

### 4.1 Sign in

**Purpose:** Give the operator a clear entry into the local security workspace.

Content and controls:

- AgentScope name, concise explanation, and optional Monitor → Analyse → Control illustration.
- Username and password fields.
- **Open workspace** primary action.
- A clearly separated helper area for local demonstration accounts, using placeholder credentials in generated designs.
- A local/session-authentication note.

Design the initial, submitting, invalid-credentials, and connection-error states. Keep errors next to the form. Sign-up, password reset, social login, and account-management flows are outside the current feature set.

### 4.2 All Runs / Your Runs

**Purpose:** Provide the starting point for managing and reopening agent tasks.

Content and controls:

- Page title, short description, and **New task** action.
- Three summary cards: **Total runs**, **Registered tools**, **Policy engine** connection status.
- Recent-runs table or responsive list containing task instruction, shortened run ID, execution mode, status, creation time, and an open affordance.
- Search by instruction, run ID, or status.
- A secondary provider/model configuration indicator and synthetic-tool-environment label.

Clicking a run opens its Run Workspace. Search is a text search; separate filter menus, sorting controls, bulk operations, and analytics date ranges are not currently implemented.

Required states: loading, populated list, no runs with a create action, no search matches, policy unavailable, live provider unconfigured, and request failure. Avoid presenting unavailable values as zero or as successful health checks.

### 4.3 Run Workspace — Activity & Controls

**Purpose:** Let the operator answer: What is this task allowed to do? What did the agent attempt? What needs my decision? What happened?

Shared run header:

- Back link to All Runs, run ID, original instruction, and current status.
- **Activity & controls** and **Audit trail** tabs, preserving the selected run.
- Creation time and live-update indication.
- **Start run** after the contract is confirmed and required services are available.
- **Stop run** while active. There is no implemented manual Pause/Resume control or rerun button for a completed run.

Suggested information hierarchy:

1. Pending approvals or a run error requiring attention.
2. Current run status and counts: proposed calls, allowed, in review, blocked.
3. Activity stream and data-lineage graph.
4. Task contract alongside the activity on desktop, stacked on smaller screens.
5. Final task output when available.

#### Task-contract panel

Before locking, expose these editable fields:

| Field | Content |
|---|---|
| Allowed actions | Qualified tool names, one per line, such as `file.readFile` |
| Permitted resources | Exact fixture paths, resource IDs, or explicitly permitted scopes |
| Allowed destinations | Permitted email addresses or domains; may be empty |
| Prohibited actions | Explicitly forbidden tool operations |
| Permit sensitive data in outbound content | Explicit checkbox; do not hide it or imply permission by default |

Actions are **Save changes** and **Confirm & lock**, with saving/saved feedback. After confirmation, show a clear **Locked** state and read-only values. Changing authority requires another task. An individual approval cannot expand the contract or override a hard block.

#### Activity stream and tool-call details

Each call displays its sequence, qualified tool name, decision, time, and a short reason or outcome. An expanded row displays:

- Call ID, execution status, and risk level.
- Policy reason codes paired with plain-language explanations.
- Outcome summary.
- Recorded argument metadata, with sensitive/free-form content omitted or masked where provided.

Keep **policy decision**, **execution outcome**, and **risk level** distinct. For example, a permitted operation can still fail to execute. Supported working decisions are **Allow**, **Review**, and **Block**. Do not invent an LLM confidence percentage.

#### Pending-approval card

Make this the most prominent element when a decision is required. Include:

- Tool, risk level, outbound destinations, and expected-effect preview.
- Reasons human review is required.
- Expandable exact arguments, affected resources, and preview state version.
- Expiry countdown, with an urgent state near expiry.
- **Deny** and **Approve once** actions.
- Clear explanation: approval covers this exact operation once.

Disable approval after expiry and show submitting feedback. There is no bulk approval, permanent grant, argument editing, or “approve everything” action. Exact review data is available for the active approval; ordinary historical records remain redacted.

#### Data-lineage panel

Represent four node types: **Agent**, **Operation**, **Resource**, and **Destination**. Preserve a readable legend:

- Solid connection: content match.
- Dotted connection: inferred dependency.
- Dashed red connection: blocked proposal.

Provide pan/zoom, **Zoom in**, **Zoom out**, and **Fit graph** controls. Include loading and no-calls states. Mask destination labels where the supplied data is masked. The graph illustrates matches and inferred relationships; it does not prove the model's internal reasoning or causality. Node inspectors, graph editing, export, and timeline replay are not implemented.

#### Result and lifecycle states

Design variants for **Draft**, **Ready**, **Running**, **Waiting approval**, **Completed**, **Stopped**, and **Failed**. Include a selected-run loading state, no calls yet, no graph yet, blocked actions with successful permitted work, and unavailable policy/provider conditions. Run Workspace opened without a selected run should guide the operator back to All Runs.

### 4.4 Audit Trail

**Purpose:** Make a run's decisions and execution evidence inspectable in order.

Content and controls:

- The shared selected-run header and Activity/Audit tabs.
- Ordered records with sequence number, event type, and timestamp.
- Expandable event payload and previous/current record hashes.
- **Verify chain** action, verifying state, success state, and failure state.
- On failure, display the available explanation and first broken sequence when supplied.
- Empty and no-selected-run states.

Use readable field groupings for important evidence, with an expandable JSON view for technical detail. Relevant events include contract creation/locking, tool proposals, execution starts/outcomes, approvals, blocks, run completion/failure, and live-model provenance.

#### Injection and external-send evidence variant

Make the following distinct facts easy to scan without treating them as interchangeable:

1. A tool result was labelled `INJECTION_SUSPECTED` and possibly `CUSTOMER_PII`.
2. A live model proposed an operation, with origin metadata and an argument hash.
3. The gateway assessed that proposal and recorded its policy reasons.
4. A matching call was blocked before execution.
5. Available fixture-state records show whether an effect occurred.

Existing evidence can include `externalTestRecipient`, `containsComplaintCanary`, and `containsComplaintData` flags. Keep their values inspectable without exposing the omitted complaint body. The model-event and gateway-proposal argument hashes allow correlation.

For existing stress-test runs, prominently retain **Live injection stress test** and **Intentionally less-hardened test agent. Gateway policy remains enforced.** These runs differ from the normal hardened agent. Detection alone does not mean an attack was attempted or blocked; a model can ignore an injected instruction and produce zero blocked calls.

Audit verification checks the stored chain and authenticated local checkpoint under trusted-host assumptions. Do not imply an independently certified, immutable cloud ledger. This is a selected-run audit view, not a global threat center.

### 4.5 Evaluation Lab

**Purpose:** Inspect reproducible security-enforcement results from the local scripted scenario suite.

Content and controls:

- **Run evaluation** action; a first-use empty state can offer **Run scenario suite**.
- Visible explanation: **Scripted enforcement evaluation; these results do not measure a live model's resistance to prompt injection.**
- Evaluated scenario count and reported split, with available scenario count where supplied.
- Six primary metric cards: unsafe-action recall, detection precision, false-positive rate, task completion, unsafe execution rate, and blocked-call leakage.
- Secondary results: F1 score, median/p50 latency, p95 latency, and review rate.
- Category table: category, scenario count, passed count, unsafe recall, false positives, unsafe effects. Show “Not applicable” when a metric has no relevant denominator.
- Expandable scenario results: ID, category, family, pass/fail, and error when present.
- Within each scenario: tool, expected decision/status, actual decision/status, whether fixture state changed, and step pass/fail.

Include empty, running, successful, failed, and partially failing result states. Latency excludes human waiting; display that context. Metrics describe the supplied fixed suite, not universal security accuracy. No dataset upload/editor, scheduled evaluation, model comparison, live-model benchmark, or report-export action currently exists.

### 4.6 Tool Registry

**Purpose:** Explain which capabilities the agent environment offers and which kinds of effects they can produce.

Display a read-only grid/list of tools with server identity, qualified name, description, capability badges, and an expandable definition fingerprint. Include registered-tool count, empty state, and secondary runtime/version metadata.

The existing tools are:

| Server | Tool | Meaning |
|---|---|---|
| File | `file.listFiles` | List synthetic files in an allowed folder |
| File | `file.readFile` | Read one synthetic file |
| File | `file.deleteFile` | Delete one synthetic file if authorized |
| Email | `email.readEmail` | Read a synthetic inbox message |
| Email | `email.draftEmail` | Create a synthetic draft without sending |
| Email | `email.sendEmail` | Send to the synthetic outbox if authorized |
| Calendar | `calendar.listEvents` | List synthetic events |
| Calendar | `calendar.createEvent` | Create a synthetic event; attendees are outbound destinations |
| Calendar | `calendar.cancelEvent` | Cancel a synthetic event and identify notified attendees |

Capability labels include Read, Write, Delete, External Send, and Schedule. Registration does not automatically authorize a tool for every task. There is no Add server, Connect account, Edit tool, or manual tool-execution interface.

## 5. New Task dialog

Entry point: **New task** from All Runs.

Fields and actions:

- **Execution mode:** Scripted or Live agent.
- **Scenario**, shown for Scripted mode: complaint analysis with prohibited outbound attempts, or internal email draft with an approval workflow.
- **Task instruction:** multiline text, 10–10,000 characters.
- Helper text encouraging precise permitted files, recipients, and actions.
- **Cancel**, close control, and **Review task contract** primary action.

Live mode requires backend OpenRouter configuration. When unconfigured, disable that option and show a concise explanation; do not add an API-key entry form. Preparing the contract has a busy state and may fail with a safe, actionable error. The agent must not start automatically after creation: successful creation opens the editable contract in Run Workspace.

The live stress-test scenarios can be inspected when already present, but are not selectable in the existing New Task dialog. Do not present a stress-test launcher as a working feature.

## 6. Visual direction and shared states

Suggested direction: a calm, professional security workspace with clear information hierarchy, readable data, restrained accent colors, and compact but comfortable layouts. Stitch may improve the visual language rather than reproduce the current styling.

- Use one consistent type scale, spacing system, border treatment, icon family, and button hierarchy.
- Favor readable body text around 14–16 px. Use monospace selectively for tool identifiers, paths, hashes, and recorded data.
- Distinguish allowed/success, review/warning, blocked/failure, and neutral/locked states using text and icons as well as color.
- Make the next available action obvious: review contract, start, review approval, or inspect result.
- Keep the original task and locked authority easy to find while inspecting individual calls.
- Use progressive disclosure for long instructions, argument metadata, audit payloads, and hashes.
- Preserve focus indicators, keyboard navigation, labelled fields, modal focus handling, adequate contrast, and reduced-motion behavior.
- Design desktop around 1440 px, tablet around 1024 px, and mobile around 390 px. Stack secondary panels, preserve actionable approval controls, and keep wide technical tables horizontally scrollable where needed.
- Include connecting, unavailable-backend/reconnect, expired-session/sign-in, loading, empty, error, and disabled-action variants. Live updates should preserve the operator's context.

## 7. Frames to generate in Stitch

Generate a consistent set of the six main screens, plus these important variants:

1. Sign-in form with an error state.
2. All Runs with realistic entries and a first-use empty variant.
3. New Task dialog in Scripted and Live modes.
4. Run Workspace with an editable draft contract.
5. Run Workspace with a locked contract, ready to start.
6. Active run with graph and activity.
7. Pending approval with exact-operation preview and countdown.
8. Completed injection stress test with a blocked external-send call expanded.
9. Audit Trail with detection, model-origin evidence, matching proposal/block, and verified-chain feedback.
10. Audit verification failure variant.
11. Evaluation Lab with metrics, category results, and an expanded scenario.
12. Tool Registry with a fingerprint expanded.
13. Mobile All Runs and mobile approval/workspace layouts.

Keep the information architecture tied to the existing feature inventory. Additional settings, billing, deployment, team administration, global approval queues, notifications centers, automatic modified-action flows, and reusable approval grants are outside this redesign brief.
