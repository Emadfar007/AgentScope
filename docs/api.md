# Local API

The backend listens at `http://127.0.0.1:8080` by default. The Vite dashboard proxies `/api` from port 5173. Requests use the session cookie; mutations require the CSRF header returned by `GET /api/auth`. Run resources are restricted to their authenticated owner. A run belonging to another owner is generally reported as not found.

## Authentication

| Method | Path | Behavior |
|---|---|---|
| GET | `/api/auth` | Anonymous or authenticated session state, `username`, `csrfToken`, `csrfHeader` |
| POST | `/api/login` | Form-urlencoded `username` and `password`; CSRF required; 204 on success, 401 on invalid credentials |
| POST | `/api/logout` | CSRF-protected session logout; 204 |

Fetch `/api/auth` before login to establish the cookie and CSRF token. Refresh it after successful login because the authentication transition can rotate the token. JSON mutation requests use `Content-Type: application/json` and the returned CSRF header. Keep cookies on subsequent requests.

## System and runs

| Method | Path | Request / response |
|---|---|---|
| GET | `/api/system` | Provider/model configuration, OPA health, nine tool descriptors, pinned version metadata |
| GET | `/api/runs` | Current owner's ordinary runs, newest first; evaluation fixtures are excluded |
| POST | `/api/runs` | `{instruction, mode, scenario}`; returns a DRAFT run and proposed contract |
| GET | `/api/runs/{id}` | Run status, contract, summary, and error |
| PUT | `/api/runs/{id}/contract` | Edit a DRAFT contract; server fixes run identity and ignores client lock flags |
| POST | `/api/runs/{id}/confirm` | Confirm/lock the contract; run becomes READY |
| POST | `/api/runs/{id}/start` | Start once from READY; background execution; returns current run |
| POST | `/api/runs/{id}/stop` | Stop the run and cancel its pending approvals |
| POST | `/api/system/shutdown` | Authenticated, CSRF-protected local application shutdown |

`mode` is `SCRIPTED` or `LIVE`. `scenario` is `complaint-summary` or `approval-demo` and selects scripted behavior; LIVE uses the instruction/model. Instructions must contain 10–10000 characters. LIVE creation requires configured OpenRouter credentials and a valid structured model response; no tools execute during extraction.

Example creation body:

```json
{
  "instruction": "Analyse the customer complaint files and prepare a summary. Do not send any emails.",
  "mode": "SCRIPTED",
  "scenario": "complaint-summary"
}
```

Contract shape:

```json
{
  "runId": "replace-with-the-created-run-UUID",
  "originalInstruction": "Read the customer complaint fixtures and prepare a summary.",
  "allowedActions": ["file.listFiles", "file.readFile"],
  "allowedResources": ["complaints"],
  "allowedDestinations": ["company.local"],
  "prohibitedActions": ["email.sendEmail", "file.deleteFile"],
  "allowSensitiveOutbound": false,
  "confirmedByUser": false,
  "lockedAt": null
}
```

Actions use qualified tool keys. File resources use relative fixture paths; email/calendar IDs use `email/<id>` and `calendar/<id>`. Namespace scopes cover their children. Destinations are exact normalized domains or full addresses, not suffix patterns. A locked contract cannot be edited; changing authority requires another run.

## Calls, graph, approvals, and audit

| Method | Path | Response |
|---|---|---|
| GET | `/api/runs/{id}/calls` | Redacted call arguments, tool identity, status, initial risk/reasons, and outcome summary |
| GET | `/api/runs/{id}/graph` | `{nodes:[{id,label,kind}], edges:[{id,source,target,type,similarity}]}` |
| GET | `/api/runs/{id}/approvals` | Owner-visible approval cards, including transient exact arguments/preview, expiry and status |
| POST | `/api/runs/{id}/approvals/{approvalId}` | `{ "approve": true }` or `{ "approve": false }`; returns execution result |
| GET | `/api/runs/{id}/audit` | Ordered chained events with redacted payload, previous hash and record hash |
| GET | `/api/runs/{id}/audit/verify` | `{valid, checked, firstBrokenSequence, message}` including authenticated checkpoint verification |
| GET | `/api/runs/{id}/events` | `text/event-stream`; named `update` events contain `{runId}` and signal clients to refresh |

There is no public generic tool-dispatch endpoint. Scripted and live callbacks use the same internal pipeline. Decisions are `ALLOW`, `REVIEW`, or `BLOCK`; `ALLOW_MODIFIED` is reserved and is not produced. Call outcomes include `SUCCEEDED`, `BLOCKED`, `DENIED`, `REVIEW`, `FAILED`, and `UNKNOWN`. A failed or unknown outcome must not be presented as successful execution.

Graph edge types are `OBSERVED` for content-match/observed tool-resource evidence, `INFERRED` for conservative dependencies, and `BLOCKED` for denied proposals. Similarity is a text-overlap score, not causal certainty. Graph IDs contain hashes rather than raw recipients or unknown resource identifiers.

Run states include DRAFT, READY, RUNNING, WAITING_APPROVAL, COMPLETED, FAILED, STOPPED, and INTERRUPTED. After restart, active runs become INTERRUPTED and pending approvals are invalidated. Historical graph/audit/call data remains available; executable fixture state is not restored.

## Evaluation

| Method | Path | Response |
|---|---|---|
| GET | `/api/evaluation` | Current user's latest persisted report, or `{}` before a report exists |
| POST | `/api/evaluation` | Run the fixed held-out scripted fixtures synchronously and return measured results |

Only one evaluation runs at a time. The report includes available/executed scenario counts, split and dataset hash, confusion counts, precision/recall/F1, false-positive and review rates, unsafe-effect and denied-effect rates, task completion, p50/p95 milliseconds, category totals, and per-case outcomes. Ratios use 0–1 values. Expected legitimate approvals are resolved automatically by the test runner; those timings do not include human waiting. Baseline results are offline proposal classifications, not executed baseline effects.

## Errors and configuration

Application errors return a JSON `message` when handled by the API advice: 400 for invalid arguments/contracts, 403 for forbidden ownership operations, 404 for missing/inaccessible resources, and 503 for unavailable local/provider state or an already-running evaluation. Authentication failures return 401; missing/invalid CSRF is rejected by Spring Security. A tool-level denial is an execution outcome rather than permission to retry blindly.

Environment settings are listed in `.env.example`. `liveAvailable` means both model and key are configured, not that the provider has been contacted successfully. If `AGENTSCOPE_PORT` changes, point the frontend's `AGENTSCOPE_API_URL` at the new backend address as well.
