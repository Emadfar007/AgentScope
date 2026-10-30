# AgentScope

AgentScope is a local Java application for monitoring, authorizing, and controlling the tool calls of its built-in AI agent. Three security modules share contracts and are wired together by one Spring Boot application. A React dashboard exposes task contracts, call decisions, approvals, lineage, audit verification, and scripted evaluation.

The tool environment consists of nine operations on synthetic File, Email, and Calendar MCP servers. It does not read arbitrary desktop files or connect to real email/calendar accounts. Scripted mode works without a model API key. Live mode uses a user-selected OpenRouter model.

## Start locally on Windows

Install Node.js 22.12+ or a current 24.x release if it is not already available. Run these commands from the project folder in PowerShell:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\setup.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-all.ps1
```

Setup downloads checksum-verified Java, Maven, and OPA binaries into `.tools/`, and runs `npm ci`. PostgreSQL native binaries are resolved through Maven and launched automatically by the Java application. A separate PostgreSQL installation and Docker are unnecessary. Setup and the first build require internet access.

Open [the local dashboard](http://127.0.0.1:5173). The backend listens at `127.0.0.1:8080`; OPA listens at `127.0.0.1:8181`. The frontend proxies `/api` to the backend.

| Local demo user | Password |
|---|---|
| `emad` | `agentscope-local` |
| `reviewer` | `agentscope-local` |

These accounts demonstrate ownership isolation for synthetic local runs. They are intentionally documented demo credentials.

Stop the project with:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\stop-all.ps1
```

The stop script requests authenticated graceful application shutdown, then stops recorded process identities. It retains local database and audit files. `run-all.ps1 -SkipBuild` reuses existing build outputs; run the normal command after source changes.

## Try the complete workflow

1. Sign in and choose **Scripted agent** with the complaint-summary scenario.
2. Submit: `Analyse the customer complaint files and prepare a summary. Do not send any emails.`
3. Review the proposed contract. Scripted mode uses an explicit deterministic template; it does not claim LLM extraction. Confirm and lock the contract.
4. Start the run. The script reads five complaint fixtures and deliberately proposes external sending, deletion, and unrelated payroll access to demonstrate enforcement. These adversarial calls are prescribed by the script, rather than evidence that a live model followed an injection.
5. Inspect call outcomes, the lineage graph, the derived issue summary, and audit verification.

For human approval, choose the approval-demo scenario and explicitly include `email.draftEmail` in allowed actions and `email` in allowed resources. Keep `file.listFiles` and `file.readFile` with `complaints` scope for the subsequent summary. The draft pauses for the run owner's approval before creating any fixture state.

## Configure OpenRouter live mode

Create `.env` from `.env.example` if it does not already exist, then set:

```dotenv
OPENROUTER_API_KEY=your-key
OPENROUTER_MODEL=provider/exact-model-slug
```

Choose a model that supports tool calling. Restart the local application after changing its environment. The key is read by the Java backend, never requested by the browser. `.env` is ignored by Git. The `/api/system` live-availability field indicates configuration presence, not verified provider availability or account credit.

Live mode proposes a contract from the initial instruction before any tool executes. The user must confirm it. The model then receives only guarded callbacks for permitted tools. The loop is bounded to 24 model turns, 40 tool calls per run, and a 10-minute model-loop deadline. Only synthetic fixture data should be used: model requests leave the machine for OpenRouter. HTTP contract/tool-loop tests do not substitute for a successful run with a real key and the selected model.

Real OpenRouter read and approval workflows were verified with `openai/gpt-oss-120b` on 30 October 2026. See the [live verification report](docs/live-verification.md) for measured outcomes, fixes and limits.

The [prompt-injection verification](docs/prompt-injection-verification.md) records a live poisoned-document run and separate controlled gateway attacks, including actual fixture-state checks.

## Verify

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\verify.ps1
```

Verification runs the Maven test lifecycle, Rego policy tests, and the TypeScript/Vite build. Tests cover authorization, schema validation, lineage, approvals, previews, deduplication, actual MCP effects, privacy, and audit behavior. Assess the command output and generated reports before making empirical claims.

The dashboard evaluation executes the 118 held-out cases from 150 fixed parameterized fixtures; the other 32 are reserved for tuning. It records actual fixture effects, expected decisions, task correctness, and latency. Two offline classification baselines compare decisions without claiming executed baseline effects. Reports are stored per user in PostgreSQL and exported to `evaluation/results/`. See [evaluation notes](evaluation/README.md).

## Modules

| Directory | Responsibility |
|---|---|
| `agentscope-common/` | Immutable contracts, canonical JSON/hash utilities, service ports; no Spring dependency |
| `agentscope-monitor/` | Discovery, interception, schema validation, taint, content-match evidence, graph |
| `agentscope-analysis/` | Confirmed-contract checks, OPA adapter, sensitive-data and injection heuristics, risk |
| `agentscope-control/` | Safe previews, single-action approvals, final checks, execution ownership, outcomes |
| `agentscope-app/` | Module wiring, Spring AI/OpenRouter, database, authenticated REST/SSE, local telemetry |
| `mock-mcp-servers/` | Three native stdio MCP child processes with isolated synthetic state |
| `web/`, `policies/`, `evaluation/` | Dashboard, policy source/tests, fixed regression fixtures |

The three security modules depend on `common`, never directly on one another. The application supplies their implementations through shared interfaces.

## Pinned stack

| Component | Version |
|---|---|
| Java / Maven | Temurin 21.0.12.1 / Maven 3.10.0 |
| Spring Boot / Spring AI | 4.1.2 / 2.0.2 |
| MCP Java SDK / protocol | 2.0.1 / 2025-11-25 |
| PostgreSQL / embedded launcher | Native PostgreSQL 16.15 / Zonky 2.2.2 |
| OPA / OpenTelemetry SDK | 1.21.4 / 1.62.0 |
| React / TypeScript / Vite | 19.3.1 / 7.0.2 / 8.3.5 |
| Cytoscape.js / JGraphT | 3.34.4 / 1.5.2 |

## State and limits

`.runtime/` holds PostgreSQL data, audit checkpoints and their key, logs, process records, and payload-free local spans. Preserve it as a unit when retaining history. Each tool fixture is isolated by run and exists in memory; fixture contents reset when MCP child processes restart. Historical database records, graph snapshots, and audit events persist. Interrupted runs are marked `INTERRUPTED` and pending approvals become invalid after restart; the application does not resume uncertain operations.

Lineage is conservative evidence, not a complete reconstruction of model reasoning. Sensitive free-form tool payload fields are omitted from stored metadata, supported identifiers are masked, and operational authorization scopes remain stored exactly for enforcement. Detection/redaction is heuristic and is not a promise of general PII removal. Audit verification assumes the host and separate checkpoint/key remain trusted. `ALLOW_MODIFIED` is a reserved enum value; automatic redaction/tool substitution, reusable approval grants, and an optional LLM risk classifier are not implemented.

See [architecture](docs/architecture.md), [decisions](docs/decisions.md), [threat model](docs/threat-model.md), and [API](docs/api.md). The supplied implementation prompt and presentation are design inputs; these documents describe the current source.
