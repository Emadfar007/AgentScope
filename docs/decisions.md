# Implementation decisions

| Decision | Reason and consequence |
|---|---|
| Native local modular application | Keeps the three Java modules independently testable while using one application for integration. No hosting stage is part of this project. |
| Shared ports, application wiring | Security modules depend only on `common`; the app chooses concrete monitoring, analysis, controller, database, and MCP adapters. |
| PostgreSQL launched by Zonky | Uses real PostgreSQL without requiring Docker or a separately installed service. Data remains under `.runtime/postgres`. |
| Official SDK over stdio | Runs three actual MCP servers. Preview, run identity, revision, and deduplication metadata travel through MCP request `_meta`, not agent-controlled business arguments. |
| Operator-owned tool identities/capabilities | A qualified server/tool identity avoids name collisions. Provider descriptions and annotations do not grant permissions. Changed definitions are untrusted until explicitly reviewed. |
| Contract authorization before risk | Out-of-contract actions are blocked. Risk only determines review for an otherwise authorized action. Locked authority cannot be widened by a tool result or ordinary approval. |
| Single-action approvals | Bind owner, run/call, tool definition, arguments, contract hash, previewed effect/revision, and expiry. No reusable grants. Fresh authorization is checked immediately before execution. |
| All permitted state changes require review | Keeps the first implementation's behavior explicit. Preview must be safe and available. Hidden notification destinations, such as existing calendar attendees, are checked from the preview too. |
| Uncertain outcomes are explicit | `UNKNOWN` prevents a lost response or recording failure from being presented as success or automatically retried. Native fixture providers deduplicate idempotency keys. |
| Conservative labels plus matching evidence | Run labels protect against paraphrases that defeat text overlap. Hashed shingles support content-match edges, not a causal proof or calibrated confidence. Labels cannot be cleared by the model. |
| OpenRouter is optional | Scripted mode needs no provider. Live mode uses env-only credentials and a selected tool-calling model. Real provider/model success must be verified separately from HTTP mock tests. |
| Persist only necessary metadata | Free-form tool body/content/subject/description payloads are omitted from stored metadata; supported identifiers are masked. Exact routing/resource scopes remain stored because they define authorization. Exact approval content is transient and owner-accessible. |
| Separate authenticated audit checkpoint | Chained SQL events plus a local HMAC checkpoint detect changed or truncated SQL history while the host/key/checkpoint remain trusted. This does not protect against host compromise or malicious rollback of all local state. |
| Minimal local telemetry | Asynchronous OpenTelemetry spans contain identifiers, tool/decision metadata, and timing only. Telemetry export is not an authorization dependency. |
| Fixed evaluation partitions | 150 parameterized cases, 32 tuning and 118 held-out; families do not cross partitions. Report actual fixture effects and legitimate task correctness alongside classification. Baseline comparisons are explicitly offline predictions. |

## Deliberate boundaries

`ALLOW_MODIFIED` remains a reserved contract enum. Automatic payload redaction for execution, tool substitution, reusable approval grants, and the optional LLM risk classifier are not implemented. A denial can explain the permitted direction without silently executing a replacement action.

The report is the agent's final dashboard response; there is no arbitrary file-writing capability. The scripted summary derives its issue counts from the fixture results. Its adversarial sends/deletes/payroll access are prescribed test proposals. Live behavior is reported as observed rather than forced to match the script.

The supported fixture resource vocabulary is relative file paths plus `email/<id>` and `calendar/<id>` namespaces. The system does not claim to enforce every natural-language nuance, such as arbitrary temporal selectors or all possible task meanings. The user reviews a structured contract, and evaluation labels that explicit scope.

Policy source is versioned in the repository and reevaluated at dispatch. The current policy result revision is `agentscope-v1`, not a cryptographic policy-bundle identifier. Treat policy edits as a local application restart/new-run operation rather than hot-changing authority during pending approvals.
