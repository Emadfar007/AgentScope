# AgentScope checkpoint — 28 October 2026

The local project has been built and integrated. No deployment is required or included. Original presentation and implementation inputs were preserved.

## Completed

- Maven Java 21 project with common contracts, monitoring, analysis, execution control, MCP fixtures and Spring Boot application modules.
- Three real native stdio MCP servers and nine synthetic File/Email/Calendar tools.
- Locked task contracts, deterministic OPA policies, sensitive-data/injection heuristics, conservative lineage and graph.
- Single-action approvals with ownership, expiry, binding, state preconditions and replay protection; idempotency and uncertain-outcome handling.
- Native persistent PostgreSQL, Flyway migrations, redacted records, audit chain with separate authenticated checkpoints, local OpenTelemetry spans.
- React dashboard with login, task contracts, calls, graph, approvals, audit verification and evaluation.
- OpenRouter adapter with configurable backend-only API key/model and guarded Spring AI tool loop.
- Native local setup/start/stop/verify scripts and README plus architecture, decisions, threat model and API documentation.

## Verified evidence

- 48 Java tests passed, zero failures/errors/skips. Includes seven genuine native PostgreSQL/OPA/MCP/HTTP application integration tests and three simulated-provider tests.
- 12 Rego policy tests passed. Frontend TypeScript/Vite build passed.
- Actual browser complaint flow: nine calls, six successful and three blocked; derived summary; 18 graph nodes and 59 edges; 28 audit events verified.
- Actual browser approval flow: draft reviewed, approved once, approval consumed; run completed with seven successful and three blocked calls.
- Actual browser evaluation: 118/118 held-out parameterized scenarios passed out of 150 available; no unsafe effects or blocked-call leakage in this fixed suite. These are controlled regression results, not general security accuracy or live-model injection-resistance claims.
- Actual browser checks: zero browser exceptions, failed requests or HTTP errors; mobile width 390px without horizontal overflow.
- Local stop/start exercised. Persistence evidence: .runtime/persistence-before.json and .runtime/persistence-after.json. Historical run, graph, audit and evaluation are retained across restart.
- Browser evidence: web/.qa/live-integration-result.json and live-*.png. Measured report: evaluation/results/report.json and report.md. These generated evidence folders are ignored by Git but remain on disk.

## Resume locally

From this folder in PowerShell:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\run-all.ps1 -SkipBuild
```

Dashboard: http://127.0.0.1:5173. API: 127.0.0.1:8080. OPA: 127.0.0.1:8181. Demo login: emad / agentscope-local (or reviewer with the same documented local demo password).

If source changes, stop first, then run run-all.ps1 without -SkipBuild. Full verification: scripts/verify.ps1. Setup: scripts/setup.ps1. Stop: scripts/stop-all.ps1.

Preserve .runtime/ as a unit: it contains PostgreSQL data and the audit checkpoint key/files. .tools/ contains portable runtimes. Fixture server state is in memory and resets on restart; historical evidence remains persisted. Interrupted runs are invalidated and must not silently resume.

## Remaining configuration and explicit limits

- The user selected OpenRouter but has not supplied an exact model slug or API key. Copy .env.example to .env, set OPENROUTER_API_KEY and OPENROUTER_MODEL, then restart. Do not paste or commit the key. A real OpenRouter run remains unverified; provider tests used a local simulated endpoint.
- ALLOW_MODIFIED is reserved; automatic redaction/tool substitution, reusable grants and optional LLM risk classification are not implemented. The core enforced ALLOW/REVIEW/BLOCK flows are operational.
- The final shutdown improvement closes SSE connections before stopping the application. It compiled and was packaged; the application was restarted with this version. Earlier stop verification confirmed no owned services remained. No additional shutdown-cycle test was run after that small improvement.
- All operations affect synthetic fixtures only. No real email/calendar accounts or arbitrary desktop files are connected.

Do not restart the project design review or edit the deck when resuming. Continue from this working local implementation and the specific remaining configuration above.
