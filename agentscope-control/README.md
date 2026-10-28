# Execution control module

`DefaultExecutionController` implements the shared `ExecutionController` port without Spring dependencies. Its constructor receives `ToolTransport`, `AuditStore`, and `SecurityAnalyzer`. An overload also accepts `Clock` and approval lifetime for deterministic tests.

The controller owns the executable transport. Callers submit immutable proposals and independently computed assessments. It rechecks the assessment, confirmed contract, identity and argument hash rather than trusting an incoming `ALLOW`.

## Execution behavior

- A blocked proposal returns a structured denial without discovering, previewing or invoking a tool.
- Every mutation requires a non-mutating preview and one owner approval. A `REVIEW` read also requires approval.
- Preview notification destinations must belong to the locked contract, including recipients hidden behind a calendar event ID.
- Approval binds owner, run and call, server/tool identity and definition hash, canonical arguments, contract hash, preview state/effect and expiry.
- Approval consumption, cancellation and dispatch are serialized. Repeated pending submission shares one request, and consumed or expired approvals cannot execute again.
- Immediately before dispatch the controller rediscovers the descriptor, reassesses policy and checks the preview state/effect. The fixture server independently checks its state version during the operation.
- `EXECUTION_STARTED` must be durably recorded before invocation. Audit failure prevents dispatch.
- A definite server rejection produces `FAILED`. A timeout/disconnect during execution produces `UNKNOWN` and cannot be automatically retried. Successful operations use the call UUID as their idempotency key.
- Results are inspected before returning to agent context. Audit events contain metadata and label types, never raw tool arguments, results or preview bodies.

The app records returned results in monitoring and persistence, presents approvals only to the run owner, and resumes agent work after resolution. The controller never waits for browser interaction inside a tool call.

## Restart boundary

Pending approval payloads and the in-process deduplication cache are ephemeral. A restarted application must invalidate interrupted runs/approvals rather than replay them. The mock tools separately deduplicate during their process lifetime; their entire synthetic state resets on process restart. This module does not claim distributed exactly-once execution against real providers.

## Verification

From the repository root:

```powershell
.\mvnw.cmd -B -ntp -pl agentscope-control -am test
```

Tests exercise all nine blocked tool identities, independent denial of forged allow decisions, single use, concurrent approval, owner checks, altered contracts/arguments, expiry, changed state/definitions, cancellation, audit failure, definite rejection and ambiguous outcomes.
