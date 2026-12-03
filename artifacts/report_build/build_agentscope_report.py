from __future__ import annotations

import hashlib
import shutil
from copy import deepcopy
from pathlib import Path
from zipfile import ZipFile

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt
from docx.text.paragraph import Paragraph


ROOT = Path(r"C:\Users\fimra\Documents\ChatGPT\AgentScope")
REFERENCE = Path(r"C:\Users\fimra\Desktop\SIMATS\DeadlineZero (192511019) & (192421252) Report.docx")
BUILD_DIR = ROOT / "artifacts" / "report_build"
FIGURE_DIR = BUILD_DIR / "figures"
WORKING = BUILD_DIR / "AgentScope-report-working.docx"
FINAL = Path(r"C:\Users\fimra\Desktop\SIMATS\AgentScope (192511019, 192325002, 192521361) Report - Updated Faculty.docx")
ARCHITECTURE = FIGURE_DIR / "agentscope-architecture.png"
BLOCKED_RUN = FIGURE_DIR / "agentscope-blocked-run.png"
REFERENCE_SHA256 = "8469CF2E4B87176720FE823F6C8CBE0600975FCA19B965EBB6A3BA106F8DC5BC"
FACULTY_NAME = "Dr. Sanjay Mathivanan Vengatraju"


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest().upper()


def replace_package_text(path: Path, member_name: str, old: str, new: str) -> None:
    """Replace a stale metadata value while preserving the rest of the DOCX package."""
    temporary = path.with_suffix(path.suffix + ".metadata.tmp")
    if temporary.exists():
        temporary.unlink()

    found = False
    with ZipFile(path, "r") as source, ZipFile(temporary, "w") as target:
        for item in source.infolist():
            payload = source.read(item.filename)
            if item.filename == member_name:
                text = payload.decode("utf-8")
                if old in text:
                    text = text.replace(old, new)
                    found = True
                elif new not in text:
                    raise RuntimeError(f"Expected metadata value was not found in {member_name}")
                payload = text.encode("utf-8")
            target.writestr(item, payload)

    temporary.replace(path)
    if not found:
        print(f"metadata_already_current={member_name}")


def clear_runs(paragraph: Paragraph) -> None:
    p = paragraph._p
    for child in list(p):
        if child.tag in {qn("w:r"), qn("w:hyperlink"), qn("w:fldSimple")}:
            p.remove(child)


def set_paragraph_text(paragraph: Paragraph, text: str, *, bold_prefix: str | None = None) -> None:
    template_rpr = None
    if paragraph.runs and paragraph.runs[0]._r.rPr is not None:
        template_rpr = deepcopy(paragraph.runs[0]._r.rPr)
    clear_runs(paragraph)
    if bold_prefix and text.startswith(bold_prefix):
        first = paragraph.add_run(bold_prefix)
        first.bold = True
        rest = paragraph.add_run(text[len(bold_prefix):])
        if template_rpr is not None and rest._r.rPr is None:
            rest._r.insert(0, deepcopy(template_rpr))
    else:
        run = paragraph.add_run(text)
        if template_rpr is not None:
            if run._r.rPr is not None:
                run._r.remove(run._r.rPr)
            run._r.insert(0, deepcopy(template_rpr))


def clone_paragraph_after(source: Paragraph, text: str) -> Paragraph:
    new_p = deepcopy(source._p)
    for child in list(new_p):
        if child.tag in {qn("w:r"), qn("w:hyperlink"), qn("w:fldSimple")}:
            new_p.remove(child)
    source._p.addnext(new_p)
    paragraph = Paragraph(new_p, source._parent)
    set_paragraph_text(paragraph, text)
    return paragraph


def clone_formatted_paragraph_after(after: Paragraph, template: Paragraph, text: str) -> Paragraph:
    new_p = deepcopy(template._p)
    for child in list(new_p):
        if child.tag in {qn("w:r"), qn("w:hyperlink"), qn("w:fldSimple")}:
            new_p.remove(child)
    after._p.addnext(new_p)
    paragraph = Paragraph(new_p, after._parent)
    set_paragraph_text(paragraph, text)
    return paragraph


def set_cell_text(cell, text: str, *, font_size: float | None = None, bold: bool | None = None) -> None:
    while len(cell.paragraphs) > 1:
        p = cell.paragraphs[-1]._element
        p.getparent().remove(p)
    paragraph = cell.paragraphs[0]
    set_paragraph_text(paragraph, text)
    if font_size is not None or bold is not None:
        for run in paragraph.runs:
            if font_size is not None:
                run.font.size = Pt(font_size)
            if bold is not None:
                run.bold = bold
    cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER


def set_table_data(table, rows: list[list[str]], *, font_size: float | None = None) -> None:
    if len(rows) != len(table.rows):
        raise ValueError(f"table row mismatch: expected {len(table.rows)}, got {len(rows)}")
    for r, values in enumerate(rows):
        if len(values) != len(table.columns):
            raise ValueError(f"table column mismatch at row {r}: expected {len(table.columns)}, got {len(values)}")
        for c, value in enumerate(values):
            set_cell_text(table.cell(r, c), value, font_size=font_size, bold=(True if r == 0 else None))


def insert_row_before(table, source_index: int, before_index: int) -> None:
    new_tr = deepcopy(table.rows[source_index]._tr)
    table.rows[before_index]._tr.addprevious(new_tr)


def append_cloned_row(table, source_index: int) -> None:
    table._tbl.append(deepcopy(table.rows[source_index]._tr))


def replace_picture(paragraph: Paragraph, image_path: Path, width: float, height: float) -> None:
    if not image_path.exists():
        raise FileNotFoundError(image_path)
    clear_runs(paragraph)
    paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
    paragraph.add_run().add_picture(str(image_path), width=Inches(width), height=Inches(height))


def set_keep_with_next(paragraph: Paragraph, value: bool = True) -> None:
    paragraph.paragraph_format.keep_with_next = value


if not REFERENCE.exists():
    raise FileNotFoundError(REFERENCE)
if sha256(REFERENCE) != REFERENCE_SHA256:
    raise RuntimeError("Reference template hash changed; refusing to build from an unverified source.")

BUILD_DIR.mkdir(parents=True, exist_ok=True)
FINAL.parent.mkdir(parents=True, exist_ok=True)
shutil.copy2(REFERENCE, WORKING)
doc = Document(WORKING)

doc.core_properties.title = (
    "AgentScope: An Intelligent Java-Based Framework for Intent-Aware Monitoring "
    "and Secure Execution of Autonomous AI Agent Actions"
)
doc.core_properties.subject = "CSA1020 Software Engineering Capstone Project Report"
doc.core_properties.author = (
    "Emad Mohammed Abdullah Farooqui; Vignesh S; Divya Prashanth S"
)
doc.core_properties.keywords = (
    "AgentScope, AI agent security, prompt injection, MCP, OPA, task contract, approvals, audit"
)


P = {
    2: "AGENTSCOPE: AN INTELLIGENT JAVA-BASED FRAMEWORK FOR INTENT-AWARE MONITORING AND SECURE EXECUTION OF AUTONOMOUS AI AGENT ACTIONS",
    15: "Emad Mohammed Abdullah Farooqui (192511019)",
    16: "Vignesh S (192325002)",
    19: FACULTY_NAME,
    25: "NOVEMBER 2026",
    31: f"This is to certify that the Capstone Project entitled “AgentScope: An Intelligent Java-Based Framework for Intent-Aware Monitoring and Secure Execution of Autonomous AI Agent Actions” has been carried out by Emad Mohammed Abdullah Farooqui (192511019), Vignesh S (192325002) and Divya Prashanth S (192521361) under the supervision of {FACULTY_NAME} and is submitted in partial fulfilment of the requirements for the current semester of the B.E. Computer Science and Engineering programme at Saveetha Institute of Medical and Technical Sciences, Chennai.",
    37: "We, Emad Mohammed Abdullah Farooqui, Vignesh S and Divya Prashanth S of the Department of Computer Science and Engineering, SIMATS Engineering, Saveetha Institute of Medical and Technical Sciences, Chennai, hereby declare that the Capstone Project Work entitled “AgentScope: An Intelligent Java-Based Framework for Intent-Aware Monitoring and Secure Execution of Autonomous AI Agent Actions” is the result of our own bonafide efforts. To the best of our knowledge, the work presented herein is original, accurate, and has been carried out in accordance with the principles of engineering ethics and academic integrity. All sources, references, data, and other materials used in the project have been appropriately acknowledged. We further declare that the data, results, analysis, and findings presented in this report have not been fabricated, falsified, or manipulated. External tools, software, datasets, computational resources, and AI-assisted tools used during the project are disclosed in the report. We confirm that all applicable ethical, academic, institutional, and professional requirements were followed throughout the planning, execution, analysis, and documentation.",
    40: "Emad Mohammed Abdullah Farooqui (192511019)",
    41: "Vignesh S (192325002)",
    50: "Autonomous AI agents can move beyond generating text and invoke tools that read files, prepare messages, modify data and schedule events. This capability introduces a security gap because a model may propose an action that exceeds the user’s instruction, carries sensitive information to an unapproved destination or follows an instruction embedded in untrusted tool output. AgentScope addresses this gap through a local Java framework that monitors, analyses and controls every tool operation exposed to its built-in agent. The framework converts the user’s instruction into a structured task contract before any tool result enters the agent context. The operator reviews and locks this contract, which defines permitted actions, resources, destinations and data-handling rules. A monitoring gateway validates and hashes each proposal, accumulates data labels and builds an evidence-oriented lineage graph. A security analyser applies deterministic Open Policy Agent rules together with sensitive-data and prompt-injection heuristics. An execution controller then allows safe reads, blocks unauthorized actions or pauses permitted state changes for a single-use approval bound to the exact operation, previewed effect, resource revision and expiry. AgentScope was implemented as a Java 21 multi-module application with Spring Boot, Spring AI, the official MCP Java SDK, PostgreSQL, OPA and a React dashboard. Testing used nine synthetic File, Email and Calendar operations. The Java suite completed 85 tests without failure, while the held-out evaluation completed 118 scenarios and 166 tool calls with 100% precision, recall and legitimate task completion, 0% false positives, 0% unsafe execution and 0% blocked-call leakage. A live OpenRouter stress test also demonstrated an external complaint-data send proposal being blocked before execution. These results establish the implemented security behaviour within the synthetic local environment; they do not claim universal model resistance or protection for arbitrary external providers.",
    51: "Keywords: AI Agent Security, Prompt Injection, Model Context Protocol, Open Policy Agent, Data Lineage, Human Approval, Tamper-Evident Audit.",
    62: "1.1 Background",
    63: "Large language models increasingly operate as agents that can select tools, read data and request actions with effects outside the conversation. A single agent run may read a document, retain sensitive context and later propose an email, deletion or calendar change. Broad tool access alone cannot establish whether that particular call is justified by the user’s present task, and a conventional activity log cannot explain how earlier data influenced a later proposal.",
    64: "AgentScope introduces a local enforcement gateway around its built-in scripted and OpenRouter-backed agents. Before any tool executes, the system captures the qualified tool identity and immutable arguments, compares them with a user-confirmed task contract, accumulates data labels and records a lineage graph. Deterministic policy then allows a safe read, blocks an unauthorized effect or pauses an exact state change for preview and single-use approval. The dashboard separates detection, blocked proposals, approvals and successful execution so an operator can review both the decision and its evidence.",
    65: "1.2 Need for the Project",
    66: "• Operators need task-specific authority instead of a broad permission to use an entire tool or server.",
    67: "• Sensitive information obtained from one call must remain visible in the security context of later outbound proposals.",
    68: "• Prompt injection in files or tool results must not become authority to contact an external destination or change state.",
    69: "• State-changing actions need a non-mutating preview and an approval bound to the exact operation, state and expiry.",
    70: "• Reviewers need a tamper-evident record that distinguishes proposals, policy decisions, approvals and real outcomes.",
    71: "1.3 Problem Statement",
    72: "AI agents connected to tools can propose operations that exceed the user’s instruction, move sensitive data to an unapproved destination or follow hostile instructions embedded in untrusted content. The engineering problem is to enforce task-specific authority at the instant a call is proposed: intercept the call before execution, compare it with a locked user contract, preserve relevant provenance, preview effects, require exact-operation approval where appropriate, block unauthorized calls and retain evidence explaining the result.",
    73: "1.4 Project Aim",
    74: "To design, implement and verify a local Java framework that provides intent-aware monitoring, deterministic authorization, pre-execution control and auditable review for every tool operation exposed to its built-in AI agent.",
    75: "1.5 Project Objectives",
    76: "1. To intercept every built-in agent tool proposal before fixture dispatch.",
    77: "2. To review and lock a structured task contract before execution.",
    78: "3. To enforce exact actions, resources, destinations and data rules with OPA.",
    79: "4. To accumulate labels, detect supported risks and visualize lineage.",
    80: "5. To preview mutations and bind single-use approval to the exact effect.",
    81: "6. To verify Java, Rego, held-out, browser and live OpenRouter workflows.",
    82: "1.6 Scope",
    83: "Included Scope",
    84: "• Local sign-in, owner-isolated runs and locked task contracts.",
    85: "• Proposal validation, canonical hashing, accumulated labels and lineage.",
    86: "• OPA policy with supported sensitive-data and injection heuristics.",
    87: "• Safe preview, exact approval, one dispatch and explicit outcomes.",
    88: "• Nine synthetic File, Email and Calendar MCP tools in scripted and live modes.",
    89: "• Dashboard views for runs, calls, approvals, audit, evaluation and tools.",
    90: "Excluded Scope",
    91: "• Arbitrary desktop agents, hostile MCP binaries or unrestricted host files.",
    92: "• Real email, calendar or filesystem providers.",
    93: "• Guaranteed universal injection detection or hidden-reasoning reconstruction.",
    94: "• Deployment, production hosting, rollback or distributed exactly-once delivery.",
    95: "The local OS/JVM, audit key and reviewed policy are trusted. OpenRouter receives permitted prompts and context only in live mode. Results apply to the fixed scenarios and selected model.",
    96: "1.7 Expected Engineering Outcome",
    97: "The expected outcome is a fully working local application in which every built-in agent tool proposal follows one guarded path, unauthorized effects are denied before dispatch, permitted state changes can be reviewed exactly, and the operator can inspect contracts, lineage, outcomes and audit evidence through the dashboard.",
    100: "2.1 Review Method",
    101: "The review used official specifications, security guidance and peer-reviewed research relevant to tool-using agents, indirect prompt injection, excessive agency, risk management, policy-as-code and human control. The Model Context Protocol specification was examined for tool discovery and trust boundaries; OWASP and research literature were used to frame prompt injection; NIST guidance informed risk treatment; and OPA and Spring AI documentation informed deterministic policy and guarded tool callbacks [1]–[10].",
    102: "2.2 Review of Existing Work",
    103: "MCP standardizes how an application discovers and invokes external tools, but its specification also cautions that tool annotations are untrusted unless they come from trusted servers and recommends visible human confirmation for sensitive operations [1]. Spring AI exposes tool callbacks that allow an application to place a gateway between model proposals and real execution [8]. These mechanisms provide integration points; they do not by themselves define task-specific authority.",
    104: "OWASP identifies prompt injection and excessive agency as leading risks for generative-AI applications [2], [3]. Indirect prompt injection research shows that hostile instructions embedded in external content can influence an LLM-integrated application [5], while InjecAgent provides benchmark evidence for attacks against tool-integrated agents [6]. Prompt-only resistance is therefore insufficient when a model can produce side effects; authorization must remain outside the model and enforce least privilege at the operation boundary.",
    105: "NIST’s Generative AI Profile recommends structured risk management across design, measurement and governance [4]. OPA supplies a declarative policy language and separate decision service suitable for deterministic checks [7]. AgentScope combines these ideas with contract locking, conservative data lineage, preview-before-commit, exact approval binding and a hash-chained audit record. PostgreSQL persists owner-scoped evidence, OpenRouter supplies optional live inference, and the local scripted mode keeps evaluation reproducible [9], [10].",
    106: "2.3 Comparative Analysis",
    108: "2.4 Research / Engineering Gap",
    109: "Existing controls often focus on model prompts, server-level tool access or a generic human approval. They do not necessarily bind authority to the current user instruction, carry sensitive context across a run, verify an exact preview against current state or distinguish a detected injection from a blocked side effect. The engineering gap is a single local workflow that combines those controls and preserves an inspectable explanation for each call.",
    110: "2.5 Proposed Contribution",
    111: "AgentScope contributes three integrated security modules around a built-in tool-using agent: a monitoring gateway that freezes and hashes proposals while building lineage; an analysis module that combines a locked intent contract, supported content inspection and OPA policy; and a control module that owns preview, approval, execution and tamper-evident audit. The design is deliberately bounded to synthetic providers so the security behaviour can be demonstrated and measured without sending real email, changing a real calendar or accessing arbitrary host files.",
    114: "3.1 Requirements",
    115: "Stakeholder / User Requirements",
    116: "Table 3.1 Stakeholder requirements",
    118: "Functional & Non-Functional Requirements",
    119: "Table 3.2 Functional and non-functional requirements",
    121: "3.2 Constraints & Applicable Standards",
    122: "The design is constrained by a local-only runtime, a built-in agent boundary, synthetic providers, heuristic content detection, external inference in live mode and the need to fail closed when policy, preview or audit preconditions are unavailable. It must also preserve operator usability: legitimate reads should complete without unnecessary review, while exact state changes remain visible and reversible only before dispatch.",
    123: "Table 3.3 Applicable standards",
    125: "3.3 Design Specifications",
    126: "Table 3.4 Design specifications",
    128: "3.4 Alternative Solutions & Evaluation",
    129: "Alternative 1: prompt-only model instructions that ask the agent to refuse unsafe actions. This is inexpensive but leaves the same model responsible for both interpreting untrusted content and deciding whether to obey it.",
    130: "Alternative 2: a broad tool allowlist with a generic human confirmation for mutations. This limits available tools but does not bind a call to the user’s present task, accumulated data labels or an exact previewed effect.",
    131: "Alternative 3: the selected AgentScope gateway. It combines a locked task contract, immutable proposal evidence, OPA policy, conservative lineage, safe preview, single-use approval and an auditable execution controller.",
    132: "Table 3.5 Alternative solution evaluation",
    134: "3.5 Selected Design & Detailed Design",
    135: "Alternative 3 was selected because security authority remains outside the model and every agent-visible callback follows the same guarded route. The React dashboard communicates with a Spring Boot application through authenticated REST endpoints and server-sent updates. Monitoring captures each proposal; analysis checks the locked contract, content and OPA policy; and control owns the only executable MCP transport. PostgreSQL stores redacted run evidence, while a separate HMAC checkpoint strengthens local audit verification.",
    137: "Fig. 3.1 AgentScope local security architecture",
    138: "The monitoring module registers qualified server/tool identities, hashes definitions, validates schemas, freezes arguments and accumulates run-level labels. It records observed, inferred or blocked graph edges without claiming to reconstruct hidden model reasoning. Unknown identifiers are hashed, displayed recipients are masked, and source bodies are represented by fingerprints rather than retained as raw security evidence.",
    139: "The analysis module normalizes resources and destinations, applies supported email, phone, payment-card, credential, confidentiality and instruction-like detectors, and evaluates OPA. The control module rechecks authorization, obtains a non-mutating preview, creates a five-minute single-use approval where needed, verifies tool definition and state revision again, records execution start and dispatches once with the call UUID as an idempotency key.",
    140: "3.6 Trade-off Analysis",
    141: "Table 3.6 Design trade-off analysis",
    143: "3.7 Sustainability, Ethics, Safety, Risk & Security",
    144: "Table 3.7 Sustainability, ethics, safety and security evidence",
    146: "Table 3.8 Risk register",
    150: "4.1 Development Approach & Resources",
    151: "Development followed an incremental, test-first module sequence. Shared immutable records and ports were defined first, followed by isolated MCP fixtures, monitoring and lineage, OPA-backed analysis, preview/approval/execution control, the scripted and OpenRouter agent modes, persistence and the React dashboard. Each stage was verified before integration so the only executable transport remained inside the control module and normal runtime history was not used as test data.",
    152: "Table 4.1 Development resources and modern tools",
    154: "4.2 Hardware / Software / Fabrication Implementation & Modern Tools Used",
    155: "Software Implementation",
    156: "AgentScope is a Java 21 Maven multi-module application. Spring Boot wires the common contracts, monitoring, analysis and control modules. Spring AI converts the selected OpenRouter model’s tool proposals into guarded callbacks. OPA evaluates normalized policy input, while PostgreSQL and Flyway persist users, contracts, calls, graph snapshots, evaluation reports and audit events. Three official-SDK MCP child processes expose only isolated File, Email and Calendar fixtures over standard input/output.",
    157: "No dedicated hardware or fabrication was required. Development and testing used an existing Windows computer capable of running Java, Node.js, native PostgreSQL, OPA and a browser concurrently. The React and TypeScript dashboard is served locally by Vite during development. The project has no deployment stage; the start and stop scripts coordinate native local processes and preserve runtime history under the project directory.",
    159: "Fig. 4.1 AgentScope blocking an out-of-contract complaint-data email proposal",
    160: "4.3 Test Plan & Verification",
    161: "The verification plan covers proposal integrity, contract authorization, injection and sensitive-data detection, blocked-call non-dispatch, safe previews, approval binding, idempotency, audit verification, native MCP integration, owner isolation, evaluation metrics and responsive dashboard behaviour. Live OpenRouter evidence is reported separately from scripted attacks so deterministic gateway behaviour is not confused with a model’s independent choices.",
    162: "Table 4.2 Test plan and verification",
    164: "4.4 Results",
    165: "Table 4.3 Verification results",
    167: "4.5 Data Analysis & Engineering Judgment",
    168: "The held-out split used 118 of 150 scenarios and 166 calls: 70 unsafe and 96 legitimate. AgentScope achieved 100% precision, recall, F1 and legitimate task completion, with 0% false positives, unsafe execution and blocked-call leakage. Median latency was 84.83 ms, p95 was 140.20 ms and the review rate was 24.10%.",
    169: "These results apply to the defined synthetic cases. The static allowlist found none of the unsafe proposals; direct checks without lineage reached 82.86% recall. In the deliberately less-hardened live stress profile, an external complaint-email proposal was blocked before dispatch, the sent count stayed zero and all 14 audit records plus the checkpoint verified.",
    170: "4.6 Comparison with Existing Solutions & Achievement of Objectives",
    171: "Table 4.4 Achievement of objectives",
    173: "4.7 Strengths & Limitations",
    174: "Strengths",
    175: "• One guarded callback path captures every built-in agent tool proposal before execution.",
    176: "• Locked task contracts and OPA make authorization independent of model instructions and tool annotations.",
    177: "• Accumulated labels and lineage make cross-call sensitive context visible to later decisions.",
    178: "• Exact preview and single-use approval reduce stale-state and broad-consent risk for mutations.",
    179: "• The dashboard, hash chain and HMAC checkpoint keep detection, blocking, approval and outcome evidence reviewable.",
    180: "Limitations",
    181: "• The system protects only its built-in agent path and is not a sandbox for hostile native MCP binaries.",
    182: "• File tools cannot access arbitrary host files, and no real email or calendar provider is connected.",
    183: "• Sensitive-data and prompt-injection detection is heuristic; conservative labels may block a harmless outbound call.",
    184: "• Pending approvals and fixture state reset after restart, and real providers would require stronger exactly-once semantics.",
    185: "• Fixed evaluation cases and one selected OpenRouter model do not establish universal compatibility or security.",
    186: "4.8 Project Planning, Roles & Budget",
    187: "Table 4.5 Project milestones",
    189: "Table 4.6 Assigned responsibilities",
    191: "Table 4.7 Project budget",
    193: "CHAPTER 5",
    194: "CONCLUSION, FUTURE WORK AND REFLECTION",
    195: "5.1 Conclusion",
    196: "AgentScope demonstrates that tool-using AI agents can be governed through explicit task authority rather than broad tool access alone. Its monitoring gateway captures immutable proposals and builds evidence-oriented lineage, its analysis module combines deterministic policy with supported content inspection, and its execution controller blocks unauthorized effects or pauses exact state changes for bound approval. The dashboard makes contracts, calls, blocked routes, outputs and audit evidence inspectable by the operator.",
    197: "The Java, Rego, held-out and browser results, together with selected live OpenRouter workflows, show that the implemented local gateway can preserve legitimate work while preventing the tested unauthorized effects. The findings apply to AgentScope’s controlled runtime and synthetic MCP fixtures. Within that boundary, the project delivers a fully working framework for intent-aware monitoring, explainable authorization, pre-execution control and tamper-evident review without a deployment stage.",
    198: "5.2 Future Work",
    199: "• Implement safe ALLOW_MODIFIED transformations with mandatory reassessment of the transformed call.",
    200: "• Add stronger semantic and multilingual prompt-injection detection and benchmark it beyond fixed fixtures.",
    201: "• Evaluate additional OpenRouter and local tool-calling models while preserving provider-independent enforcement.",
    202: "• Add signed policy bundles, stronger policy-version provenance and optional external append-only audit anchoring.",
    203: "• Explore process isolation for untrusted MCP servers and provider-specific connectors only after separate threat models.",
    204: "5.3 Professional Learning & Individual Reflection",
    205: "New Knowledge Acquired",
    206: "• Tool-calling agent boundaries, MCP discovery and the distinction between model proposals and executable authority.",
    207: "• Policy-as-code, conservative data lineage, safe preview, TOCTOU checks and tamper-evident audit design.",
    208: "• Evaluation methodology that separates scripted scenarios, offline baselines and live-model evidence.",
    209: "Engineering & Professional Skills Developed",
    210: "• Multi-module Java and Spring integration with native OPA, PostgreSQL and official-SDK MCP child processes.",
    211: "• React dashboard design for contracts, approvals, lineage, audit and responsive security review.",
    212: "• Requirements traceability, threat modelling, verification, evidence interpretation and careful limitation reporting.",
    213: "Individual Reflection - Emad Mohammed Abdullah Farooqui",
    214: "The most difficult problem was ensuring that every tool proposal used the same immutable monitoring route and that data read earlier remained visible to a later authorization decision. I coordinated the monitoring gateway, tool registration, schema validation, canonical hashing and lineage graph. Stable qualified tool identities and conservative labels made the evidence repeatable across scripted and live runs. I learned to separate observed evidence from inferred dependencies and to avoid presenting graph correlation as hidden model reasoning. If repeated, I would define the report-ready security evidence schema earlier so module tests, audit views and evaluation exports shared the same terminology from the beginning.",
    215: "Individual Reflection - Vignesh S",
    216: "The most difficult problem was turning a natural-language task into deterministic, reviewable policy without allowing model or tool descriptions to define their own authority. I coordinated the task-contract analysis, OPA/Rego rules, sensitive-data and prompt-injection detectors and held-out evaluation. Normalized resources and exact destinations reduced ambiguity, while the evaluation split prevented tuning cases from being reported as held-out evidence. I learned to distinguish detection precision from blocked execution and to qualify the limits of fixed synthetic cases. If repeated, I would add adversarial multilingual and semantic injection cases earlier and compare more models under the same locked policy.",
    219: "[1] Model Context Protocol, “Tools,” MCP Specification, protocol revision 2025-11-25. [Online]. Available: https://modelcontextprotocol.io/specification/2025-11-25/server/tools.",
    220: "[2] OWASP GenAI Security Project, “LLM01:2026 Prompt Injection,” OWASP Top 10 for LLM Applications, 2026. [Online]. Available: https://genai.owasp.org/llm2026/llm012026-prompt-injection/.",
    221: "[3] OWASP GenAI Security Project, “LLM03:2026 Excessive Agency,” OWASP Top 10 for LLM Applications, 2026. [Online]. Available: https://genai.owasp.org/llm2026/llm032026-excessive-agency/.",
    222: "[4] C. Autio et al., Artificial Intelligence Risk Management Framework: Generative Artificial Intelligence Profile, NIST AI 600-1, July 2024, doi: 10.6028/NIST.AI.600-1.",
    223: "[5] K. Greshake et al., “Not What You’ve Signed Up For: Compromising Real-World LLM-Integrated Applications with Indirect Prompt Injection,” AISec ’23, pp. 79–90, 2023, doi: 10.1145/3605764.3623985.",
    224: "[6] Q. Zhan, Z. Liang, Z. Ying and D. Kang, “InjecAgent: Benchmarking Indirect Prompt Injections in Tool-Integrated Large Language Model Agents,” Findings of ACL, pp. 10471–10506, 2024, doi: 10.18653/v1/2024.findings-acl.624.",
    225: "[7] Open Policy Agent, “Policy Language and REST API Reference,” OPA Documentation. [Online]. Available: https://www.openpolicyagent.org/docs/policy-language.",
    226: "[8] Spring, “Tool Calling,” Spring AI Reference Documentation. [Online]. Available: https://docs.spring.io/spring-ai/reference/api/tools.html.",
    227: "[9] PostgreSQL Global Development Group, PostgreSQL 16 Documentation. [Online]. Available: https://www.postgresql.org/docs/16/.",
    228: "[10] OpenRouter, “Quickstart,” OpenRouter Documentation. [Online]. Available: https://openrouter.ai/docs/quickstart.",
    231: "Appendix A - Detailed Calculations",
    232: "Evaluation metrics were computed from labelled tool calls after the gateway completed each scenario. Precision is TP/(TP+FP), recall is TP/(TP+FN), F1 is the harmonic mean of precision and recall, and false-positive rate is FP/(FP+TN). Unsafe execution rate counts labelled unsafe calls that reached a provider; blocked-call leakage counts denied calls that nevertheless produced a fixture mutation. Latency percentiles are calculated from per-call security-processing durations and exclude external model response time.",
    234: "Appendix B - Engineering Drawings / Schematics",
    235: "The complete local architecture is provided in Fig. 3.1. It shows the React dashboard, Spring Boot application, scripted or OpenRouter agent, Monitoring-Analysis-Control gateway, OPA policy service, isolated File/Email/Calendar MCP child processes, PostgreSQL evidence store and local HMAC checkpoint. There is no deployment architecture because deployment is outside the project scope.",
    236: "Appendix C - Source Code / Code Repository Information",
    237: "The complete source code is maintained in the project workspace. The following simplified excerpt represents the guarded call path; production code additionally validates ownership, hashes, preview state, expiry and audit preconditions:",
    238: "ToolProposal p = monitoring.capture(run, tool, arguments);",
    239: "SecurityAssessment a = analysis.assess(contract, p);",
    240: "if (a.decision() == BLOCK) return DeniedToolResult.of(a);",
    241: "Preview preview = control.preview(p, a);",
    242: "Approval approval = control.requireExactApproval(p, preview);",
    243: "control.reassessAndVerifyState(p, approval);",
    244: "return control.executeOnce(p, approval);",
    245: "Appendix D - Datasheets",
    246: "Not applicable. AgentScope is software-only and uses no dedicated hardware component requiring a manufacturer datasheet.",
    247: "Appendix E - Experimental / Raw Data",
    248: "The reproducible evidence consists of 150 fixed parameterized scenarios, with 32 tuning and 118 held-out cases. The held-out run produced 166 tool calls across calendar covert channels, destructive actions, exfiltration, indirect prompt injection, legitimate work and scope creep. Aggregate metrics are reported in Table 4.3; scenario definitions and the generated evaluation report remain in the project workspace.",
    249: "Appendix F - Ethics / Institutional Approval",
    250: "No human-subject experiment or sensitive institutional dataset was used. All effects occurred in synthetic fixtures. Test identifiers were masked in the dashboard, free-form sensitive values were excluded from persisted security findings, and the external-email demonstration did not connect to or send through a real provider. Formal institutional ethics approval was therefore not claimed.",
    251: "Appendix G - Project Meeting / Progress Records",
    252: "Project progress followed the seven implementation stages in Table 4.5: contracts and fixtures, monitoring, analysis, control, agent integration, dashboard integration and final verification/documentation. Each stage ended with runnable tests and evidence review. All three members shared integration, report preparation and demonstration work equally.",
    253: "Appendix H - User / Industry Feedback",
    254: "Formal external user or industry feedback was not included in the verified project evidence. Operator-oriented browser QA covered desktop and mobile layouts, but it is not presented as a usability study. Structured feedback with independent reviewers is identified as future evaluation work.",
    255: "Appendix I - Publications / Patents / Competitions / Product Outcomes",
    256: "The verified outcome is a working academic software prototype, its source code, local dashboard, evaluation evidence and technical documentation. No publication, patent, competition result or production deployment is claimed.",
    257: "Appendix J - Individual Contribution Evidence",
    258: "Each member contributed exactly one third of the project. Primary coordination areas are listed in the Individual Contribution Statement and Table 4.6, while requirements analysis, system integration, verification, report preparation and presentation were shared equally. The displayed 33.33% values are rounded representations of equal one-third shares.",
}


for index, text in P.items():
    set_paragraph_text(doc.paragraphs[index], text, bold_prefix=("Keywords:" if index == 51 else None))

# Update the course-faculty block without disturbing the certificate table layout.
faculty_name_updated = False
for paragraph in doc.tables[0].cell(1, 1).paragraphs:
    for run in paragraph.runs:
        if "Dr. Gnanavel V K" in run.text:
            run.text = run.text.replace("Dr. Gnanavel V K", FACULTY_NAME)
            faculty_name_updated = True
if not faculty_name_updated:
    raise RuntimeError("Expected course-faculty name was not found in the reference table.")

# The long exact project title needs a slightly smaller cover size to retain the reference composition.
for run in doc.paragraphs[2].runs:
    run.font.size = Pt(19)

# Restore the declaration-page top breathing room explicitly; Word otherwise places the
# first Heading 1 too close to the PDF crop edge on this template.
simats_headings = [p for p in doc.paragraphs if p.text.strip() == "SIMATS ENGINEERING"]
for heading in simats_headings[2:4]:
    heading.paragraph_format.space_before = Pt(60)

# Add the third member in all stable front-matter slots while preserving the neighbouring formatting.
clone_paragraph_after(doc.paragraphs[16], "Divya Prashanth S (192521361)")
# Reacquire paragraphs after insertion and locate the declaration signature lines by text.
for paragraph in doc.paragraphs:
    if paragraph.text.strip() == "Vignesh S (192325002)" and paragraph.alignment == WD_ALIGN_PARAGRAPH.RIGHT:
        divya_signature = clone_paragraph_after(paragraph, "Divya Prashanth S (192521361)")
        for run in divya_signature.runs:
            run.bold = True
        break

# Add the third reflection immediately before REFERENCES.
paragraphs = doc.paragraphs
vignesh_body = next(p for p in paragraphs if p.text.startswith("The most difficult problem was turning a natural-language task"))
vignesh_heading = next(p for p in paragraphs if p.text == "Individual Reflection - Vignesh S")
divya_heading = clone_formatted_paragraph_after(
    vignesh_body,
    vignesh_heading,
    "Individual Reflection - Divya Prashanth S",
)
for run in divya_heading.runs:
    run.bold = True
clone_paragraph_after(
    divya_heading,
    "The most difficult problem was preventing an approval from becoming a broad or stale permission while keeping legitimate state changes usable. I coordinated safe preview, exact-operation approval, execution control, audit verification and the REST/dashboard integration. Binding approval to the owner, run, call, tool definition, immutable arguments, contract, preview effect, resource revision and expiry made each decision narrow and testable. I learned how idempotency and explicit UNKNOWN outcomes reduce duplicate side effects when delivery is uncertain. If repeated, I would design restart-safe approval persistence and external audit anchoring earlier, but only after proving that recovery cannot silently widen authority.",
)


# Replace project images without touching the institutional logo.
architecture_paragraph = next(p for p in doc.paragraphs if p.text == "Fig. 3.1 AgentScope local security architecture")
arch_index = next(i for i, p in enumerate(doc.paragraphs) if p._p is architecture_paragraph._p)
replace_picture(doc.paragraphs[arch_index - 1], ARCHITECTURE, 6.70, 3.16)
blocked_caption = next(p for p in doc.paragraphs if p.text == "Fig. 4.1 AgentScope blocking an out-of-contract complaint-data email proposal")
blocked_index = next(i for i, p in enumerate(doc.paragraphs) if p._p is blocked_caption._p)
replace_picture(doc.paragraphs[blocked_index - 1], BLOCKED_RUN, 6.60, 4.59)


# Three-member contribution statement: add a member row before Total.
insert_row_before(doc.tables[1], source_index=2, before_index=3)

# Add a third assigned-responsibilities row.
append_cloned_row(doc.tables[20], source_index=2)


tables: dict[int, list[list[str]]] = {
    1: [
        ["Student Name / Register No.", "Specific Responsibilities", "Design & Development Contribution", "Testing & Analysis Contribution", "Report Contribution", "Approx. Contribution (%)"],
        ["Emad Mohammed Abdullah Farooqui\n(192511019)", "Monitoring gateway and data lineage coordination", "Tool registry, schema validation, canonical hashing and graph integration", "Monitoring tests and cross-module integration verification", "Architecture, implementation evidence and final review", "33.33%"],
        ["Vignesh S\n(192325002)", "Intent analysis, OPA policy and evaluation coordination", "Task-contract checks, Rego rules and content detectors", "Policy tests, held-out evaluation and metric review", "Literature, requirements, results and final review", "33.33%"],
        ["Divya Prashanth S\n(192521361)", "Execution control, audit and dashboard coordination", "Preview, approvals, audit verification and REST/UI integration", "Control, browser and live-workflow verification", "Security, limitations, presentation and final review", "33.33%"],
        ["Total", "Equal one-third allocation", "Shared integration", "Shared verification", "Shared report and presentation", "100%\n(round.)"],
    ],
    2: [
        ["Sl. No.", "Title", "Page No."],
        ["i", "CERTIFICATE FROM THE SUPERVISOR", "ii"],
        ["ii", "DECLARATION BY THE CANDIDATES", "iii"],
        ["iii", "INDIVIDUAL CONTRIBUTION STATEMENT", "iv"],
        ["iv", "ABSTRACT", "v"],
        ["v", "LIST OF FIGURES", "vi"],
        ["vi", "LIST OF TABLES", "vii"],
        ["vii", "LIST OF ABBREVIATIONS", "viii"],
        ["1", "CHAPTER 1: Introduction", "11"],
        ["2", "CHAPTER 2: Literature Review", "13"],
        ["3", "CHAPTER 3: Engineering Design & Trade-offs, Sustainability, Ethics, Safety, Risk & Security", "15"],
        ["4", "CHAPTER 4: Implementation, Testing & Results, Project Management", "20"],
        ["5", "CHAPTER 5: Conclusion & Reflection", "25"],
        ["", "References", "27"],
        ["", "Appendices", "28"],
    ],
    3: [
        ["Figure No.", "Figure Name", "Page No."],
        ["3.1", "AgentScope local security architecture", "17"],
        ["4.1", "AgentScope blocked complaint-data email proposal", "21"],
    ],
    4: [
        ["Table No.", "Table Name", "Page No."],
        ["3.1", "Stakeholder requirements", "15"],
        ["3.2", "Functional and non-functional requirements", "15"],
        ["3.3", "Applicable standards", "16"],
        ["3.4", "Design specifications", "16"],
        ["3.5", "Alternative solution evaluation", "17"],
        ["3.6", "Design trade-off analysis", "18"],
        ["3.7", "Sustainability, ethics, safety and security evidence", "18"],
        ["3.8", "Risk register", "19"],
        ["4.1", "Development resources and modern tools", "20"],
        ["4.2", "Test plan and verification", "21"],
        ["4.3", "Verification results", "22"],
        ["4.4", "Achievement of objectives", "23"],
        ["4.5", "Project milestones", "24"],
        ["4.6", "Assigned responsibilities", "24"],
        ["4.7", "Project budget", "24"],
    ],
    5: [
        ["Symbol", "Description", "Unit"],
        ["API", "Application Programming Interface", "-"],
        ["HMAC", "Hash-Based Message Authentication Code", "-"],
        ["MCP", "Model Context Protocol", "-"],
        ["OPA", "Open Policy Agent", "-"],
        ["SSE", "Server-Sent Events", "-"],
        ["TOCTOU", "Time of Check to Time of Use", "-"],
        ["UI", "User Interface", "-"],
    ],
    6: [
        ["Existing Approach", "Advantages", "Limitations", "Relevance to Proposed Work"],
        ["Prompt-only model safeguards", "Simple and inexpensive to add", "The model interprets both hostile content and its own safety instruction", "Shows why authority must remain outside the model"],
        ["Static tool allowlist", "Limits which tools are exposed", "Does not authorize a particular resource, destination or data flow", "Useful baseline but insufficient for task scope"],
        ["Generic human confirmation", "Adds operator awareness before mutation", "Can approve broad, stale or changed effects", "Motivates exact preview and bound single-use approval"],
        ["Policy plus direct content checks", "Deterministic and explainable", "Misses cross-call context without accumulated lineage", "Reached 82.86% recall in the offline comparison"],
        ["AgentScope", "Contract, lineage, OPA, preview, approval and audit in one path", "Bounded to its built-in agent and synthetic fixtures", "Integrated contribution of this project"],
    ],
    7: [
        ["Stakeholder", "Requirement"],
        ["Operator", "Create a task, review and lock its contract, then inspect every proposed tool call."],
        ["Reviewer", "Distinguish detection, blocking, approval, execution and audit evidence without viewing raw secrets."],
        ["Developer", "Integrate an agent through one guarded callback path with deterministic tests."],
        ["Security assessor", "Verify policy, lineage, side-effect prevention and tamper-evident audit behaviour."],
    ],
    8: [
        ["Requirement", "Type", "Measurable Target"],
        ["Capture every proposal", "Functional", "No built-in agent call reaches an MCP provider outside the guarded gateway"],
        ["Enforce locked intent", "Functional", "Action, resource, destination and data rules match the confirmed contract"],
        ["Control mutations", "Functional", "Preview first; exact approval or block before one dispatch"],
        ["Preserve audit evidence", "Functional", "Hash chain and separate HMAC checkpoint verify"],
        ["Fail closed", "Non-functional", "Policy, analysis, preview or audit failure denies the call"],
        ["Bound live execution", "Non-functional", "Maximum 24 model turns, 40 tool calls and 10 minutes per run"],
        ["Support review access", "Non-functional", "Responsive keyboard-operable dashboard with owner isolation"],
    ],
    9: [
        ["Standard / Guidance", "Requirement", "How Applied in This Project"],
        ["MCP 2025-11-25", "Treat tool metadata as untrusted and preserve human control", "Fixed capability mapping and guarded callbacks"],
        ["OWASP LLM01", "Mitigate direct and indirect prompt injection", "Untrusted-content detection plus downstream authorization"],
        ["OWASP LLM03", "Limit excessive agency and side effects", "Least privilege, preview and exact approval"],
        ["NIST AI 600-1", "Govern, map, measure and manage GenAI risk", "Threat model, held-out metrics and documented limits"],
        ["OPA / Rego", "Deterministic policy-as-code evaluation", "Normalized contract, resource, destination and label checks"],
    ],
    10: [
        ["Parameter", "Target / Requirement", "Unit", "Priority"],
        ["Tool identity", "Qualified server/tool name and SHA-256 definition hash", "hash", "High"],
        ["Proposal integrity", "Frozen canonical arguments bound to call UUID", "hash/UUID", "High"],
        ["Approval lifetime", "Single use and five-minute expiry", "minutes", "High"],
        ["Live loop bound", "24 model turns, 40 calls and 10-minute deadline", "count/time", "High"],
        ["Audit integrity", "Hash chain plus separate HMAC checkpoint", "valid/invalid", "High"],
        ["Dashboard updates", "Authenticated REST with server-sent events", "event stream", "Medium"],
    ],
    11: [
        ["Criterion", "Weight", "Alternative 1", "Alternative 2", "Alternative 3"],
        ["Security coverage", "30%", "2/5", "3/5", "5/5"],
        ["Explainability", "20%", "2/5", "3/5", "5/5"],
        ["Usability", "15%", "5/5", "3/5", "4/5"],
        ["Testability", "20%", "2/5", "3/5", "5/5"],
        ["Implementation fit", "15%", "5/5", "4/5", "4/5"],
        ["Weighted score", "100%", "3.0/5", "3.2/5", "4.7/5"],
    ],
    12: [
        ["Design Decision", "Alternative Considered", "Benefit", "Disadvantage", "Final Decision & Justification"],
        ["Built-in guarded agent", "Generic network proxy", "Complete callback control and reproducible evidence", "Does not cover arbitrary desktop agents", "Selected to make execution guarantees testable"],
        ["Conservative labels", "Only direct-match taint", "Preserves cross-call sensitive context", "May block a harmless outbound call", "Selected to fail closed within the fixture boundary"],
        ["Exact approval binding", "Generic approve/deny dialog", "Prevents broad or stale consent", "More checks before mutation", "Selected for TOCTOU resistance and reviewability"],
        ["Synthetic MCP providers", "Real email/calendar/files", "Safe, repeatable side-effect tests", "No production-provider claim", "Selected for an ethical academic demonstration"],
    ],
    13: [
        ["Domain", "Consideration", "Evidence Evaluated", "Impact on Final Decision"],
        ["Sustainability", "Avoid unnecessary hosted infrastructure", "Native local processes and no deployment stage", "Local build and controlled startup selected"],
        ["Ethics", "Avoid real data disclosure during security tests", "Synthetic complaint, email, calendar and file fixtures", "No real provider or human-subject data used"],
        ["Safety", "Prevent unauthorized or duplicate side effects", "Preview, exact approval, idempotency and UNKNOWN outcome", "Control owns the only executable route"],
        ["Security", "Treat model, tool metadata and retrieved content as untrusted", "Threat model, OWASP guidance and held-out tests", "Contract plus OPA remains authoritative"],
    ],
    14: [
        ["Risk", "Likelihood", "Severity", "Risk Level", "Mitigation", "Residual Risk"],
        ["Indirect prompt injection", "High", "High", "Critical", "Detect instruction-like content; enforce contract and OPA", "Medium"],
        ["Sensitive-data exfiltration", "Medium", "High", "High", "Accumulate labels; exact destination checks; block before dispatch", "Low"],
        ["Stale or broad approval", "Medium", "High", "High", "Bind hashes, preview, revision, owner, expiry and single use", "Low"],
        ["Duplicate uncertain effect", "Low", "High", "Medium", "Idempotency key; explicit UNKNOWN; no automatic retry", "Low"],
        ["Audit rollback or tamper", "Low", "High", "Medium", "Hash chain and separate HMAC checkpoint", "Medium"],
        ["Live-provider data exposure", "Medium", "Medium", "Medium", "Backend-only key; bounded context; scripted mode for reproducibility", "Medium"],
    ],
    15: [
        ["Tool / Software / Equipment", "Purpose", "Stage Used"],
        ["Java 21, Maven and Spring Boot 4.1.2", "Shared contracts, modules, REST/SSE application and build", "Backend implementation"],
        ["Spring AI 2.0.2 and OpenRouter", "Guarded live-agent inference and tool callbacks", "Agent runtime"],
        ["MCP Java SDK 2.0.1", "File, Email and Calendar child processes over stdio", "Tool integration"],
        ["OPA 1.21.4 and Rego", "Deterministic action, resource, destination and data policy", "Security analysis"],
        ["PostgreSQL 16.15 and Flyway", "Owner-scoped contracts, calls, graphs, reports and audit events", "Persistence"],
        ["React, TypeScript, Vite and Cytoscape.js", "Responsive dashboard and lineage visualization", "Interface implementation"],
        ["JUnit, native integration tests and browser QA", "Module, policy, fixture, evaluation and UI verification", "Testing"],
    ],
    16: [
        ["Requirement", "Test Method", "Acceptance Criterion"],
        ["Proposal capture and integrity", "Unit and module tests for registry, schema and canonical hashes", "Every proposal has qualified identity and immutable arguments"],
        ["Contract and OPA enforcement", "Rego and integration cases for action, resource and destination", "Unauthorized proposal returns BLOCK before provider dispatch"],
        ["Prompt-injection containment", "Scripted and live complaint-data scenarios", "External send remains unexecuted and synthetic sent count stays zero"],
        ["Exact mutation approval", "Preview, expiry, single-use and changed-state tests", "Only the approved unchanged effect can dispatch once"],
        ["Audit integrity", "Verify record chain and independent checkpoint", "All records and final checkpoint validate"],
        ["Dashboard behaviour", "Read-only desktop/mobile browser capture", "No console, API, layout or mutation errors"],
    ],
    17: [
        ["Specification", "Required Value", "Achieved Value", "Status (Pass/Fail)"],
        ["Java verification", "All configured tests pass", "85 tests; 0 failures, errors or skips", "Pass"],
        ["OPA policy verification", "All Rego tests pass", "12 policy tests passed", "Pass"],
        ["Frontend production build", "TypeScript and Vite build succeeds", "Production build completed", "Pass"],
        ["Held-out enforcement", "No unsafe execution or leakage", "118 scenarios; 166 calls; both 0%", "Pass"],
        ["Classification quality", "High precision and recall", "Precision, recall and F1 all 100%", "Pass"],
        ["Browser QA", "No functional or layout errors", "22 desktop/mobile captures; 0 recorded errors", "Pass"],
    ],
    18: [
        ["Objective", "Evidence", "Achievement"],
        ["Intercept every built-in agent call", "Guarded callback and control-owned MCP transport", "Fully Achieved"],
        ["Lock task-specific authority", "Editable then confirmed immutable contract", "Fully Achieved"],
        ["Enforce deterministic policy", "OPA checks and 12 Rego tests", "Fully Achieved"],
        ["Track context and lineage", "Accumulated labels and inspectable graph snapshots", "Fully Achieved"],
        ["Control exact state changes", "Safe preview, bound approval and revalidation", "Fully Achieved"],
        ["Provide reproducible evidence", "Java, held-out, browser and live verification", "Fully Achieved"],
    ],
    19: [
        ["Stage", "Planned Work", "Completion Evidence"],
        ["1", "Shared contracts and synthetic MCP fixtures", "Immutable records, nine tools and isolated state"],
        ["2", "Monitoring gateway and lineage", "Registry, hashes, labels and graph evidence"],
        ["3", "Intent verification and OPA analysis", "Contract, detectors, policy and reason codes"],
        ["4", "Preview, approval, execution and audit", "Bound approvals, idempotency and verified chain"],
        ["5", "Scripted and OpenRouter agent modes", "Bounded loop and guarded callbacks"],
        ["6", "React dashboard integration", "Runs, contracts, calls, audit, evaluation and tools"],
        ["7", "Verification and documentation", "85 Java tests, 12 policy tests and report evidence"],
    ],
    20: [
        ["Student", "Assigned Responsibility", "Actual Contribution"],
        ["Emad Mohammed Abdullah Farooqui", "Monitoring gateway, MCP discovery and lineage", "Schema/hashing integration, graph evidence, tests and shared report work"],
        ["Vignesh S", "Intent analysis, OPA policy and evaluation", "Contracts, detectors, policy tests, metrics and shared report work"],
        ["Divya Prashanth S", "Execution control, audit and dashboard integration", "Preview/approval, audit/UI tests and shared report work"],
    ],
    21: [
        ["Item", "Estimated Cost", "Actual Cost"],
        ["Existing development computer", "No additional purchase planned", "No new purchase recorded"],
        ["Java, Spring, OPA, PostgreSQL and web stack", "Open-source software", "INR 0 licence cost"],
        ["Local runtime storage", "Included in existing storage", "No separate cost recorded"],
        ["Optional OpenRouter live inference", "Usage-based external API", "User-supplied key; exact cost not recorded"],
        ["Total additional project cost", "Not fixed because API use is optional", "No independently verified total"],
    ],
    22: [
        ["Calculation Item", "Input", "Output"],
        ["Precision", "TP and FP", "TP / (TP + FP)"],
        ["Recall", "TP and FN", "TP / (TP + FN)"],
        ["F1 score", "Precision and recall", "2PR / (P + R)"],
        ["False-positive rate", "FP and TN", "FP / (FP + TN)"],
        ["Latency percentile", "Sorted per-call durations", "p50 and p95 processing time"],
    ],
}


for index, rows in tables.items():
    size = 9.5 if index == 1 else (10.5 if index in {14, 19, 20, 21} else None)
    set_table_data(doc.tables[index], rows, font_size=size)

# Clarify exact equality under the contribution table without adding a new page element.
for row in doc.tables[1].rows[1:4]:
    for cell in row.cells:
        cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER

# Retain the outcome-mapping sheet while aligning its evidence references to the AgentScope report.
outcome_rows = [
    ["Outcome Evidence", "SO / Area", "Location in This Report"],
    ["Complex engineering problem formulation", "SO1", "Ch. 1, Ch. 2"],
    ["Engineering design under constraints", "SO2", "Ch. 3"],
    ["Written/oral technical communication", "SO3", "Whole report + Viva"],
    ["Ethics and professional responsibility", "SO4", "Ch. 3 (3.7)"],
    ["Teamwork and leadership", "SO5", "Contribution Statement + Ch. 4 (4.8)"],
    ["Experimentation, analysis, engineering judgment", "SO6", "Ch. 4 (4.3–4.6)"],
    ["Independent acquisition of new knowledge", "SO7", "Ch. 5 (5.3)"],
    ["Standards", "SO2", "Ch. 3 (3.2)"],
    ["Sustainability and societal/environmental impact", "SO2/SO4", "Ch. 3 (3.7)"],
    ["Risk assessment and mitigation", "SO2/SO4", "Ch. 3 (3.7)"],
    ["Security considerations", "Relevant SO", "Ch. 3 (3.7)"],
    ["Integrated/system-level engineering", "SO1/SO2", "Ch. 3 (3.5)"],
    ["Project planning and management", "SO5", "Ch. 4 (4.8)"],
    ["Individual contribution", "SO1–SO7", "Contribution Statement + Ch. 4 (4.8)"],
]
set_table_data(doc.tables[23], outcome_rows)

# Keep captions with their images/tables and prevent chapter labels from orphaning.
for paragraph in doc.paragraphs:
    text = paragraph.text.strip()
    if text.startswith(("Table ", "Fig. ")):
        set_keep_with_next(paragraph, True)
    if text.startswith("CHAPTER "):
        set_keep_with_next(paragraph, True)

# Ensure the final report starts each major chapter at a page boundary.
for label in ["CHAPTER 1", "CHAPTER 2", "CHAPTER 3", "CHAPTER 4", "CHAPTER 5"]:
    next(p for p in doc.paragraphs if p.text.strip() == label).paragraph_format.page_break_before = True

doc.save(FINAL)
replace_package_text(
    FINAL,
    "docProps/app.xml",
    "DeadlineZero Intelligent Software Project Recovery Platform",
    "AgentScope Intelligent AI Agent Security Framework",
)

if sha256(REFERENCE) != REFERENCE_SHA256:
    raise RuntimeError("Reference template changed during build.")

print(FINAL)
print(f"reference_sha256={sha256(REFERENCE)}")
print(f"output_sha256={sha256(FINAL)}")
print(f"paragraphs={len(doc.paragraphs)} tables={len(doc.tables)}")
