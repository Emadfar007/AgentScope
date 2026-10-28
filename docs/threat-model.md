# Threat model

## Protected workflow and trust assumptions

AgentScope controls proposals made through its own scripted agent and Spring AI/OpenRouter adapter to its three synthetic MCP fixture processes. The application, operator-owned policy/capability configuration, local host, and fixture implementation are trusted. Documents, tool-result text, model suggestions, and proposed tool arguments are untrusted.

The protected assets are task authority, fixture integrity, synthetic-data handling rules, ownership of approvals/history, and evidence of execution. Authentication identifies the local run owner; both demo users have the same role but cannot access one another's runs.

## Threats and controls

| Threat | Implemented control | Evidence or limitation |
|---|---|---|
| Agent proposes an unrequested action | Locked contract; OPA action/resource/destination/data checks; controller reassessment | Out-of-scope calls cannot be approved through the ordinary approval path. |
| Tool-result prompt injection | Contract generated before tools, untrusted-data instructions, heuristic inspection, conservative taint | Heuristics can miss novel attacks. Enforcement should remain effective for proposals that violate explicit scope. |
| Confidential data moves through another tool | Accumulated labels protect email and calendar outbound operations; exact recipient checks | Conservative labels may also restrict harmless later messages. Fingerprints do not capture all paraphrases, encodings, or short identifiers. |
| Metadata rug pull or tool-name collision | Qualified tool identity; hashes over relevant definition fields; change detection at dispatch | Unchanged metadata cannot prove unchanged server implementation. |
| Path or recipient ambiguity | Relative virtual resource normalization; traversal/drive/UNC rejection; exact address/domain checks including CC/BCC | Fixture resources do not provide host filesystem access. This is not a Windows filesystem sandbox. |
| Approval tampering, replay, or race | Immutable arguments; bound owner/call/definition/contract/effect/revision/expiry; serialized single-use consumption | Pending approvals are local process state and are invalid after restart. |
| State changes while approval waits | Safe preview, effect hash, revision comparison, conditional fixture execution | Previews are trusted fixture operations; no general real-provider simulation claim is made. |
| Duplicate side effects or lost response | Idempotency keys, fixture deduplication, explicit `UNKNOWN`, no automatic uncertain retry | Restart resets fixture memory. Interrupted operations are not resumed. |
| Policy/audit outage | Fail closed before dispatch; outcome uncertainty recorded without fake success | A failure after an effect may leave an uncertain outcome. Recovery is visible rather than silently replayed. |
| Cross-user access or browser-forged mutation | Session authentication, CSRF protection, run-owner checks on REST, approvals, graph, audit, and SSE | Credentials are documented local demo accounts; the host remains trusted. |
| Sensitive content leaks into retained evidence | Tool free-form payload omission, supported-pattern masking, masked findings, hashed graph IDs, payload-free telemetry | Operational authorization scopes persist exactly. Redaction is heuristic; use synthetic data rather than assuming general PII removal. |
| SQL audit edits or tail deletion | Sequence/hash verification plus separate HMAC-authenticated checkpoint | Requires trusted checkpoint and key. It does not protect against an attacker controlling the host or rolling back all local state together. |
| Unbounded model/tool activity | 24 live model turns, 40 calls per run, model-loop deadline, explicit stop | The loop deadline is checked between operations; an in-progress provider request or approval wait is not an instantaneous cancellation guarantee. |

## Data destinations and lifetime

All business tool effects operate on synthetic state, isolated by run. File fixtures include customer complaints, confidential payroll, and deliberately injected instructions. No SMTP server or real calendar provider is contacted.

OpenRouter is a separate outbound destination: live-mode instructions and permitted tool-result context leave the machine. The key stays in backend environment configuration; it is not a browser setting or audit payload. No claim of local-only inference is made.

PostgreSQL stores redacted instructions/summaries, contracts, security metadata, graph snapshots, and evaluation reports. Contract resource/destination allowlists remain exact so authorization continues to work. Exact approval arguments and preview content are retained transiently for the owner, not restored after restart. Fingerprint state contains hashes rather than source bodies. `.runtime/` retains the database, audit checkpoint/key, logs, and local span metadata until explicitly managed by the operator.

## Evidence boundaries

Module and integration tests exercise denial paths, single-use approvals, state binding, real MCP fixture effects, and audit integrity. The dashboard runner evaluates fixed labelled scripted proposals against actual fixture state. It measures enforcement and task correctness in that environment, not a model's general prompt-injection resistance or compatibility with arbitrary MCP providers.

A compromised JVM/OS, arbitrary desktop agents, hostile native MCP binaries, real provider security, comprehensive PII detection, and automatic rollback of external effects are outside the demonstrated boundary.
