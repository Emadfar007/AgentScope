# AgentScope

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

Operators and reviewers using a local agent-security workspace to inspect tasks, permissions, tool calls, approvals, and evidence. Confirmed by the user on 2 November 2026.

## Product Purpose

Monitor and control agent tool operations against a user-confirmed, locked task contract. Help the operator understand what was proposed, why it was allowed or denied, and whether an effect occurred.

## Operating Context

Existing Java/Spring application with React/TypeScript frontend. Runs locally on Windows; live inference uses OpenRouter. UI.md is the user-confirmed functional redesign brief. Preserve existing run, contract, approval, audit, evaluation, and registry behavior. No deployment stage is requested.

## Capabilities and Constraints

Six main screens including sign-in, one New Task dialog, selected-run contract and approval panels, data lineage, audit verification, scripted evaluation, and nine synthetic MCP tools. Preserve owner isolation, exact-operation approvals, locked contracts, redacted historical records, and read-only tool registry. Injection detection, actual blocked proposals, and successful execution are different states. Existing stress-test evidence must remain labelled as intentionally less-hardened; never imply default-agent compromise. No real email/calendar providers or arbitrary desktop-file access.

## Brand Commitments

Preserve AgentScope name and factual content. The user requests a redesigned visual identity using Impeccable. No palette, typeface, or competitor reference is pinned.

## Evidence on Hand

UI.md, existing frontend components, CHECKPOINT.md, and local saved dashboard screenshots under web/.qa. Real synthetic test records exist; do not invent security outcomes, notifications, activity, metrics, or customers.

## Product Principles

- Make permissions and consequences understandable before execution.
- Prioritize pending decisions and actual outcomes.
- Preserve the distinction between model resistance and gateway enforcement.
- Retain inspectable evidence without exposing omitted sensitive content.
