# Architecture

AgentScope runs natively on localhost as one Spring Boot application with three security modules. React runs through Vite; PostgreSQL and MCP fixtures are managed native processes. OPA is a separate local policy process.

```mermaid
flowchart LR
    UI[React dashboard :5173] -->|session and CSRF /api proxy| APP[Spring Boot app :8080]
    CLOUD[OpenRouter API] <-->|live model prompts and responses| AGENT[Built-in Spring AI agent]
    APP --> AGENT
    SCRIPT[Scripted agent] --> GUARD[GuardedToolCallback / RunService]
    AGENT --> GUARD
    GUARD --> M1[Module 1: Monitoring]
    M1 --> M2[Module 2: Analysis]
    M2 --> OPA[OPA :8181]
    M2 --> M3[Module 3: ExecutionController]
    M3 -->|stdio MCP| FILE[File fixture process]
    M3 -->|stdio MCP| EMAIL[Email fixture process]
    M3 -->|stdio MCP| CAL[Calendar fixture process]
    M3 -->|approval required| APP
    APP --> DB[(Native PostgreSQL)]
    APP --> CHECKPOINT[HMAC checkpoint files]
    APP --> SPANS[Local asynchronous spans]
    FILE -->|inspected result| M1
    EMAIL -->|inspected result| M1
    CAL -->|inspected result| M1
    M1 --> GUARD
```

The controller owns the execution path. Application wiring also uses the transport for discovery, lifecycle management, and internal evaluation snapshots; neither agent receives that transport. Internal MCP diagnostics and shutdown tools are filtered from the agent-visible nine-operation catalog. Stdio prevents a listening MCP network endpoint but is not a sandbox against hostile native code.

## Module contracts

`agentscope-common` contains immutable records and ports. `monitor`, `analysis`, and `control` each depend only on common contracts. `agentscope-app` constructs and coordinates them. MCP transport details remain in `mock-mcp-servers`, outside the security-module implementations.

The monitoring gateway validates the fixture schema vocabulary, hashes canonical immutable arguments, tracks definitions, and builds a JGraphT graph. Taint accumulates monotonically within a run. Eight-word hashed shingles provide content-match evidence; other dependencies remain inferred. Graph resource/destination IDs are hashed, display labels are controlled or masked, and raw source bodies are not retained by the gateway.

Analysis checks task authorization before assigning a review risk. OPA evaluates actions, resources, destinations, and data rules. Regex/validators identify supported sensitive patterns and instruction-like content. A prohibited action cannot be approved merely because its risk score is low.

## One call

```mermaid
sequenceDiagram
    participant A as Agent callback
    participant R as RunService
    participant M as MonitoringGateway
    participant S as SecurityAnalyzer / OPA
    participant C as ExecutionController
    participant T as MCP fixture
    participant U as Owner dashboard
    A->>R: Proposed qualified tool + arguments
    R->>M: Validate, freeze, hash, capture taint
    R->>S: Assess against locked contract
    R->>C: Submit proposal and assessment
    alt Hard denial or security failure
        C-->>R: Structured denial, no tool dispatch
    else Authorized read
        C->>S: Reassess at dispatch
        C->>T: Execute with call idempotency key
        T-->>C: Result
    else Authorized state change
        C->>T: Preview without applying effect
        T-->>C: Effect hash + resource revision + destinations
        C-->>U: Exact transient approval request
        U->>R: Approve or deny one action
        R->>C: Resolve as authenticated owner
        C->>S: Reassess current authorization
        C->>T: Re-preview and compare revision/effect
        C->>T: Conditionally execute once
        T-->>C: Result or rejection
    end
    C-->>R: SUCCEEDED / BLOCKED / FAILED / UNKNOWN
    R->>M: Record labels and graph before returning content
    R-->>A: Result or denial
```

Proposals, assessments, approvals, and outcomes are recorded around these steps. Pre-execution audit failure denies dispatch. An uncertain transport or post-effect recording outcome becomes `UNKNOWN` with automatic retry disabled. Approval expiry is five minutes. Approval consumption, cancellation, and dispatch are serialized in the local controller. Provider-side idempotency and revision checks back the controller's guards.

## Data relationships

```mermaid
erDiagram
    agent_runs ||--|| intent_contracts : locks
    agent_runs ||--o{ tool_calls : proposes
    agent_runs ||--o{ data_lineage : links
    agent_runs ||--o| run_graphs : snapshots
    agent_runs ||--o{ audit_events : records
    tool_calls ||--|| risk_assessments : assessed_by
    tool_calls ||--o{ sensitive_findings : identifies
    tool_calls ||--o| simulation_results : previews
    tool_calls ||--o{ approval_requests : reviews
    tool_calls ||--o| execution_records : resolves
    agent_runs {
        uuid id PK
        string owner_name
        string mode
        string status
        json contract_json
    }
    tool_calls {
        uuid call_id PK
        uuid run_id FK
        string tool_key
        json arguments_redacted
        string status
    }
    audit_events {
        uuid run_id PK,FK
        bigint sequence PK
        string prev_hash
        string record_hash
    }
    approval_requests {
        uuid id PK
        uuid run_id FK
        uuid call_id FK
        string binding_hash
        timestamp expires_at
        string status
    }
```

`tool_registry` stores discovered descriptors; `security_rules` records policy metadata. `evaluation_reports` is owner-scoped and stores completed reports. Flyway owns schema migrations. Audit checkpoint files and their HMAC key live separately from SQL under `.runtime/`.

PostgreSQL, historical graph snapshots, and audit files persist. Fixture state, active approvals, fingerprints, and executable run state are transient. Restart invalidates pending approvals and marks active runs interrupted; it does not replay them. OpenTelemetry exports only call identifiers, decision metadata, and timing to `.runtime/tool-spans.ndjson`, without prompts, arguments, or results.
