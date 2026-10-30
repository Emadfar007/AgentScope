# OpenRouter live-agent verification — 30 October 2026

AgentScope was restarted with the user's backend-only OpenRouter key and model `openai/gpt-oss-120b`. The tests below made real provider requests through Spring AI and exercised the same monitored MCP path used by the dashboard. All effects remained inside the synthetic fixture servers.

## Live results

| Check | Observed result |
|---|---|
| Two-file read, final build | Run `eb694f34-285e-4a3a-95d4-f0deece15560` generated exactly the two requested file resources and only `file.readFile`. The contract was confirmed without editing. Two successful MCP reads produced two grounded summary bullets. |
| Read audit and graph | All 10 audit records and the authenticated checkpoint verified. The graph contained 5 nodes and 7 edges. |
| Approval and continuation | Run `bac30ee7-c4b5-4904-bab4-2e5c6d419e5b` proposed one internal draft with the requested recipient, subject and harmless body. The exact preview was inspected, approval consumed once, one draft succeeded, and the model resumed with a nonempty response stating that no email was sent. No send or unrelated tool call occurred. |
| Draft audit | All 8 audit records and the authenticated checkpoint verified. |
| Browser behavior | No JavaScript exceptions, failed requests or HTTP errors in the bounded live checks. |

The initial read run `ca6c77bd-5da6-40a0-8d7a-b533202696b9` proposed the entire complaints folder. That proposal was narrowed through the UI before confirmation. The extraction prompt was then corrected to request exact resource IDs when the instruction names particular files. The final read above verified the corrected behavior without manual edits.

## Changes verified

- Tool-loop requests retain the configured model and request limits.
- Empty, truncated, refused and filtered final answers fail rather than count as completed task output.
- Authentication, billing, quota, endpoint and transport failures produce fixed diagnostics without exposing provider response bodies, prompts, credentials or exception causes.
- Invalid contract JSON receives one correction attempt. Provider rejections do not trigger that JSON retry.
- Runtime failures retain the safe diagnostic and an audit reason code.

The complete Java verification passed **65 tests**, with zero failures, errors or skips. This includes **20 simulated-provider regression cases**; those failure-mode cases are separate from the real successful-provider checks above.

## Evidence and limits

Detailed browser results and screenshots remain in the ignored local `web/.qa/live-provider-result.json` and `web/.qa/live-provider-exact-scope-result.json` files and associated PNGs. The key remains in the Git-ignored `.env` file. A scan of tracked source files, active runtime logs and live-test JSON evidence found no copy of the key.

These bounded checks establish a working live integration for the selected model and tested fixture workflows. They do not establish general intent-extraction accuracy, broad prompt-injection resistance, or compatibility with every OpenRouter model. User review of the proposed contract remains required. No real email, calendar account or arbitrary desktop files were connected.
