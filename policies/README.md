# Local policy interface

`opa run --server --addr=127.0.0.1:8181 policies/` starts the native policy server. Run `opa test policies/` for policy tests.

The Java adapter posts `{ "input": { ... } }` to `/v1/data/agentscope/decision`. Inputs contain `toolKey`, operator-owned `capabilities`, `arguments`, accumulated `labels`, normalized relative fixture `resources`, fully parsed `destinations`, and the locked `contract` fields. Output is `{ "result": { "allowed": boolean, "reasons": [{ "code": string, "message": string }], "version": "agentscope-v1" } }`.

Authorization is independent of risk. Any action outside the confirmed contract is denied. Human approval cannot override a denial. Invalid or unavailable OPA responses fail closed. `PolicyFacts.evaluateReference` is a Java reference for isolated unit tests and baseline comparisons; the running application uses OPA and never silently falls back to the reference.

Fixture resource IDs are relative virtual paths, not host filesystem access. File resources use `complaints/example.txt`; read-email IDs use `email/<id>` and calendar cancellation IDs use `calendar/<id>`. Namespace scopes `email` and `calendar` cover creation/listing and may authorize their child IDs. The Java adapter rejects traversal, drive paths, UNC paths, percent-encoded paths, and ambiguous trailing dots/spaces before policy evaluation. Domain matching uses exact normalized domains or full addresses, never suffix matching. Capability mappings are fixed by the operator for the nine fixture tools; MCP annotations do not grant authority.
