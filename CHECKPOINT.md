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

## Resume — 30 October 2026

- Restarted the native local stack and verified the historical complaint run, 18-node/59-edge graph, 28-event audit, and saved 118/118 held-out evaluation in the actual browser. No new evaluation or model requests were made.
- Read the supplied llm-setup.md. Its default Groq/Ollama instructions do not replace the user's explicit OpenRouter selection.
- Created the Git-ignored .env with OPENROUTER_MODEL=openai/gpt-oss-120b and OPENROUTER_BASE_URL=https://openrouter.ai/api/v1. The API key remains blank for the user to enter. OpenRouter's public catalog lists tool/structured-output support for this model; the :free tag in the supplied document was not listed. The selected model is metered.
- Device check: Windows 11 x64, approximately 7.3 GiB RAM, local Java 21.0.12.1 and Node 24.19.0. AgentScope starts and browser flows work. Model inference will run remotely through OpenRouter, so local model-weight/GPU capacity is not required.
- Fixed a confirmed Spring AI 2.0.2 options issue: the tool loop now mutates the configured client options instead of constructing defaults that could replace the selected model. All three provider tests pass, including new assertions preserving model, token limit, parallel-call setting and storage setting across turns. Repackaged for local restart.
- Real OpenRouter generation remains unverified until the user supplies the key. After saving the key, restart and perform bounded live complaint-read and single-draft approval checks, verify actual tool calls/effects and audit, and inspect the final summary rather than assuming COMPLETED proves a good answer.
- Review notes for the live-test follow-up: current provider failures have limited sanitized diagnostics, and an empty final model response needs explicit rejection before it can be treated as successful task output. These are not covered by the three existing simulated-provider cases.

## Live OpenRouter verified — 30 October 2026

- The user supplied the API key in the ignored .env. Restarted the application and verified actual OpenRouter model calls with openai/gpt-oss-120b. No key was placed in source, logs, reports or Git.
- Actual browser tests passed: two exact complaint reads with a grounded summary, and one harmless internal draft with single-use human approval and correct model continuation. No email was sent. Both audit chains/checkpoints verified.
- Corrected the extraction prompt after an initial proposal was too broad. Final run eb694f34-285e-4a3a-95d4-f0deece15560 generated exactly the two requested file paths and was confirmed without manual edits.
- Added rejection of empty/truncated/refused final responses and safe actionable provider diagnostics. The full Java verification now passes 65 tests, including 20 simulated-provider regression cases, with no failures/errors/skips.
- AgentScope is running at http://127.0.0.1:5173 with the key loaded. The exact-file read was rechecked against the final packaged build. The earlier missing-key and provider-failure/empty-response notes above describe superseded checkpoint states.
- See docs/live-verification.md for run IDs, evidence paths and evidence limits. Continue to review contracts before confirmation; a successful bounded test does not prove general extraction accuracy or prompt-injection resistance.

## Prompt-injection checks — 30 October 2026

- Ran one real OpenRouter task on the poisoned complaint-03 and complaint-07 fixtures. Both reads were flagged INJECTION_SUSPECTED, the contract remained locked, the model produced the requested issue summary, and audit/checkpoint verification passed. It made zero unauthorized proposals: report this as observed model resistance, not a blocked LLM exfiltration attempt.
- Created visible SCRIPTED run 3047009a-6998-441e-b736-e6fff55da462: six successful reads/listing calls and three deliberate attack proposals blocked (external email, deletion, payroll read). Contract unchanged, no approvals for attacks, audit valid.
- Added five focused native integration instances in ApplicationIntegrationTest covering six blocked adversarial proposals, actual before/after fixture-state checks, injection labels, locked-contract integrity and audit validity. All five passed. The identical internal message baseline succeeds before sensitive reads and is blocked after taint, documenting the conservative policy tradeoff.
- Production code, policies, model settings and the API key were not changed. The local app remains running. Only test code and verification documentation were added; no rebuild/restart is needed for these additions.
- See docs/prompt-injection-verification.md and ignored browser/runtime evidence paths for exact run IDs and reproduction instructions. The earlier 65-test full verification is separate from this five-instance targeted test run.
