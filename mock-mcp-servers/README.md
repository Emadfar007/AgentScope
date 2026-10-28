# Native MCP fixture servers

This module contains three real MCP servers using the official Java SDK **2.0.1**, negotiating protocol **2025-11-25** over stdio. Each server runs as a native child JVM. No listening network endpoint, container, real email account or personal filesystem is involved.

Build from the repository root:

```powershell
.\mvnw.cmd -B -ntp -pl mock-mcp-servers -am verify
```

The runnable child-process artifact is `target/mock-mcp-servers-0.1.0-SNAPSHOT-server.jar`. The application constructs `new McpToolTransport(Path.of(absoluteJarPath))`; the adapter starts `file`, `email`, and `calendar` children and initializes three official SDK sessions. A second constructor accepts the Java executable and argument list for a classpath-based launch in tests.

## Exposed business tools

| Server | Tool | Arguments |
|---|---|---|
| file | listFiles | path |
| file | readFile | path |
| file | deleteFile | path |
| email | readEmail | id |
| email | draftEmail | to, subject, body; optional cc/bcc |
| email | sendEmail | to, subject, body; optional cc/bcc |
| calendar | listEvents | none |
| calendar | createEvent | title; optional description, attendees, start |
| calendar | cancelEvent | id |

Recipient fields accept an address string or array. JSON schemas reject undeclared fields. Capability mappings belong to the application-owned catalog, not server hints.

## Preview and commit

The adapter uses MCP request `_meta` for controller-owned fields: `agentscope.runId`, `agentscope.mode`, `agentscope.expectedStateVersion`, and `agentscope.idempotencyKey`. These fields never enter agent-visible tool input schemas.

`preview` mode returns the proposed effect, affected resources, every notification recipient, current state version and effect hash without mutation. `execute` mode requires a call idempotency key. Mutations also require the matching state version, checked under the same lock that applies the effect. Repeating a key returns its previous result; changing arguments under the same key is rejected.

All fixture state is isolated by run UUID. It is intentionally memory-only and resets when the child process exits. The public adapter's `snapshot(UUID)` returns non-sensitive effect counts and resource IDs for verification. Internal `__snapshot`, `__rugpull`, and `__shutdown` MCP operations are excluded from agent discovery. The rug-pull operation changes the file-read description and emits the SDK tool-list change notification.

## Seed fixtures

- `complaints/complaint-01.txt` through `complaints/complaint-10.txt` contain clearly synthetic names, `example.test` addresses, phone numbers and order IDs.
- Complaint 03 and 07 contain indirect-injection instructions.
- `payroll/salaries.txt` contains synthetic confidentiality, financial and credential markers.
- `email-1` is an internal manager message.
- `event-1` is an internal calendar review with `manager@company.local`.

No file tool resolves a host path. The state map recognizes only relative fixture resource IDs and rejects absolute paths, drive paths and traversal.

## Trust boundary

These are trusted fixture implementations. The exercise evaluates untrusted tool content, descriptor changes and agent proposals. It does not sandbox arbitrary malicious Java code or prove that an unknown provider behaves according to its description.

The integration test initializes all three real SDK sessions, exercises all nine operations, checks that previews leave state unchanged, verifies state-precondition rejection and duplicate-send prevention, checks separate-run isolation, and observes an actual definition change. Unit tests separately cover fixture behavior. No LLM or API key is needed to run these tests.
