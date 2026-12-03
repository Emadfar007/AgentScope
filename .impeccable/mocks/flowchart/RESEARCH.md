# AgentScope flowchart concept research

Status: three comparison concepts prepared for user selection. No production UI files were changed.

## Product truths held constant

- The external email is a proposal, not an executed side effect.
- The blocked route visibly terminates at the AgentScope policy gateway.
- External recipients remain masked.
- Detection and deterministic enforcement are distinct events.
- Observed, inferred, and blocked relationships must retain different semantics.

## Patterns reviewed

- Grafana Service Graph and Node Graph: topology, state-bearing nodes, node/edge detail, graph-to-evidence navigation.
- Microsoft Power BI/Purview lineage: explicit upstream/downstream flow, focus/fit controls, bounded expansion.
- Grafana Tempo and Jaeger traces: chronological waterfall, parent/child evidence, selectable details, error focus.
- OWASP and Microsoft threat-model DFDs: external entities, processes, data stores, data flows, and explicit trust boundaries.
- Cytoscape.js: compound nodes, orthogonal/taxi edges, semantic shapes, and interactive graph navigation.
- Mermaid sequence diagrams: actor responsibility, ordered messages, notes, interruption, and termination.

## Final three

1. **Evidence pipeline** — fastest cause-to-outcome reading and the safest fit for the current graph API.
2. **Guardrail trace** — strongest proof of chronology and non-execution; requires graph, call, and audit correlation.
3. **Boundary map** — strongest expert exploration; requires explicit boundary/zone metadata to avoid inferred trust labels.

## Recommendation

Select Evidence Pipeline for the production lineage component. It materially improves hierarchy and blocked-path clarity without pretending the current graph payload contains timestamps, policy reasons, or trust-zone classifications that it does not expose.
