---
name: "AgentScope"
description: "A local neon security control board for inspectable agent operations."
colors:
  bg-0: "#06090e"
  bg-1: "#090e15"
  bg-2: "#0d141d"
  surface: "#101821"
  surface-raised: "#141f2b"
  surface-hover: "#182534"
  surface-recessed: "#0a1017"
  line: "#23303d"
  line-strong: "#344557"
  line-soft: "#1a2530"
  text: "#f2f6fb"
  text-2: "#b1bdcb"
  text-3: "#8190a3"
  text-dim: "#7a899c"
  cyan: "#38d3dc"
  blue: "#4d9cff"
  amber: "#ffb52c"
  orange: "#ff7926"
  red: "#ff5264"
  green: "#62d3a2"
  magenta: "#d46bc3"
typography:
  display:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "47px"
    fontWeight: 500
    lineHeight: 1.23
    letterSpacing: "-1.6px"
  headline:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "29px"
    fontWeight: 650
    lineHeight: 1.3
    letterSpacing: "-1px"
  title:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "14px"
    fontWeight: 650
    lineHeight: 1.5
    letterSpacing: "-0.15px"
  body:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "11px"
    fontWeight: 400
    lineHeight: 1.7
    letterSpacing: "normal"
  control:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "11px"
    fontWeight: 550
    lineHeight: 1.2
    letterSpacing: "normal"
  navigation:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "12px"
    fontWeight: 500
    lineHeight: 1.2
    letterSpacing: "normal"
  label:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "9px"
    fontWeight: 650
    lineHeight: 1.5
    letterSpacing: "0.9px"
  status:
    fontFamily: 'Inter, "Segoe UI", Arial, sans-serif'
    fontSize: "8px"
    fontWeight: 600
    lineHeight: 1.1
    letterSpacing: "0.25px"
  mono:
    fontFamily: '"Cascadia Code", Consolas, monospace'
    fontSize: "10px"
    fontWeight: 500
    lineHeight: 1.7
    letterSpacing: "normal"
  graph-label:
    fontFamily: '"Segoe UI", sans-serif'
    fontSize: "10.5px"
    fontWeight: 650
    lineHeight: 1.35
    letterSpacing: "normal"
components:
  button-primary:
    backgroundColor: "{colors.cyan}"
    textColor: "#031012"
    typography: "{typography.control}"
    rounded: "7px"
    padding: "8px 13px"
    height: "35px"
  button-secondary:
    backgroundColor: "#131d28"
    textColor: "{colors.text-2}"
    typography: "{typography.control}"
    rounded: "7px"
    padding: "8px 13px"
    height: "35px"
  button-deny:
    backgroundColor: "#211117"
    textColor: "#ff9ba6"
    typography: "{typography.control}"
    rounded: "7px"
    padding: "8px 13px"
    height: "35px"
  button-approve:
    backgroundColor: "{colors.amber}"
    textColor: "#1b1000"
    typography: "{typography.control}"
    rounded: "7px"
    padding: "8px 13px"
    height: "35px"
  field:
    backgroundColor: "{colors.surface-recessed}"
    textColor: "{colors.text}"
    typography: "{typography.body}"
    rounded: "7px"
    padding: "10px 11px"
  badge-allow:
    backgroundColor: "#10251e"
    textColor: "#81e0ba"
    typography: "{typography.status}"
    rounded: "999px"
    padding: "4px 7px"
  badge-review:
    backgroundColor: "#2b2112"
    textColor: "#ffd078"
    typography: "{typography.status}"
    rounded: "999px"
    padding: "4px 7px"
  badge-block:
    backgroundColor: "#29131b"
    textColor: "#ff9ba6"
    typography: "{typography.status}"
    rounded: "999px"
    padding: "4px 7px"
  badge-locked:
    backgroundColor: "#211a31"
    textColor: "#c1adf3"
    typography: "{typography.status}"
    rounded: "999px"
    padding: "4px 7px"
  navigation-active:
    backgroundColor: "#101b27"
    textColor: "#eafcfb"
    typography: "{typography.navigation}"
    rounded: "8px"
    padding: "11px 12px"
  panel-quiet:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.text-2}"
    typography: "{typography.body}"
    rounded: "12px"
    padding: "20px 21px"
  run-stats:
    backgroundColor: "{colors.surface}"
    textColor: "{colors.text}"
    typography: "{typography.status}"
    rounded: "10px"
    padding: "16px 5px"
  approval-card:
    backgroundColor: "#241d11"
    textColor: "{colors.text-2}"
    typography: "{typography.body}"
    rounded: "12px"
    padding: "21px 23px"
  graph-route-status:
    backgroundColor: "#0b1018"
    textColor: "{colors.text}"
    typography: "{typography.status}"
    rounded: "12px"
    padding: "19px 21px"
---

# Design System: AgentScope

## Overview

**Creative North Star: "The Local Neon Security Control Board"**

AgentScope is a compact operator environment where every surface helps a reviewer trace the route from task boundary to proposal, evidence, decision, and outcome. It should feel like a local control room: deliberate, inspectable, and technically alert rather than theatrical.

Graphite-black ground, raised near-black modules, crisp steel borders, compact workhorse type, and a fixed rail-and-command-bar frame create the durable world. The lineage graph is the sole high-energy surface, using perspective measurement grids, luminous route states, and pseudo-dimensional security tiles; every other page remains a quiet instrument that supports scanning and judgment.

Semantic color is operational language, not decoration. Cyan marks active or observed control, blue identifies agent-origin signals, amber and orange carry suspicion and evidence, red marks blocked enforcement, green marks favorable completion, and magenta is reserved for contained intent that never reached its destination.

**Key Characteristics:**

- Graphite-black application ground with restrained measurement texture.
- Quiet, raised operator modules framed by steel borders.
- Compact Inter workhorse type with monospace identifiers and data.
- One consistent semantic state language from navigation through audit evidence.
- A single expressive lineage graph surrounded by low-energy instruments.
- Responsive density that preserves labels, evidence, and action context.

## Colors

The palette combines cool graphite neutrals with sparse, high-clarity signal colors whose meaning remains stable across the product.

### Primary

- **Control Cyan** (`colors.cyan`): primary actions, active navigation cues, focus rings, observed control, and the clearest current-state signal.

### Secondary

- **Agent Blue** (`colors.blue`): agent-origin identity, source-family modules, and supporting system signals that should not compete with active cyan.

### Tertiary

- **Review Amber** (`colors.amber`): pending judgment, approval, suspicion, and time-sensitive review.
- **Evidence Orange** (`colors.orange`): observed evidence routes and the motion of evidence through the graph.
- **Enforcement Red** (`colors.red`): denied operations, blocked routes, failures, and destructive refusal actions.
- **Outcome Green** (`colors.green`): allowed, completed, available, and verified favorable states.
- **Contained Magenta** (`colors.magenta`): locked or ghosted intent that was contained and never reached its destination.

### Neutral

- **Graphite Grounds** (`colors.bg-0`, `colors.bg-1`, `colors.bg-2`): the deepest canvas, shell, and secondary ground planes.
- **Module Planes** (`colors.surface`, `colors.surface-raised`, `colors.surface-hover`, `colors.surface-recessed`): standard, foreground, hover, and inset instrument layers.
- **Steel Dividers** (`colors.line`, `colors.line-strong`, `colors.line-soft`): normal frames, emphasized field borders, and quiet separators.
- **Signal Text** (`colors.text`, `colors.text-2`, `colors.text-3`, `colors.text-dim`): primary labels, readable copy, secondary metadata and placeholders, then the lowest intentional metadata tier.

### Named Rules

**The State Color Is Evidence Rule.** A signal hue must communicate an actual control, source, review, enforcement, outcome, or containment state; never spend it as generic decoration.

**The One High-Energy Surface Rule.** Strong glow, perspective grids, and pseudo-dimensional tiles belong to the live lineage graph; application ground may carry only a faint measurement grid, and ordinary panels stay quiet.

**The No Dimmer Than Dim Rule.** `colors.text-dim` is the lowest intended text tier, while placeholders use `colors.text-3`; do not introduce weaker metadata colors on the graphite ground.

## Typography

**Display Font:** Inter (with Segoe UI and Arial fallbacks)

**Body/Label Font:** Inter (with Segoe UI and Arial fallbacks)

**Mono Font:** Cascadia Code (with Consolas and monospace fallbacks)

**Character:** Inter is the implemented workhorse: compact, neutral, and direct enough for dense operator instrumentation. Monospace is reserved for run IDs, tool keys, fingerprints, hashes, recorded arguments, and other values whose structure matters; Cytoscape graph labels use Segoe UI for renderer compatibility.

### Hierarchy

- **Display** (500, 47px, 1.23): the sign-in story only; it introduces the control-room world without turning in-app pages into marketing surfaces.
- **Headline** (650, 29px, 1.3): primary page names and major run context.
- **Title** (650, 14px, 1.5): panel headings, approval titles, and compact module names.
- **Body** (400, 11px, 1.7): operational explanation, instructions, and evidence summaries.
- **Control** (550, 11px, 1.2): compact primary, secondary, deny, and approve actions.
- **Navigation** (500, 12px, 1.2): readable fixed-rail destinations.
- **Label** (650, 9px, 0.9px tracking): uppercase table headers, eyebrows, state captions, and compact control metadata.
- **Status** (600, 8px, 0.25px tracking): semantic badges, counts, and compact route states.
- **Mono** (500, 10px, 1.7): identifiers, tool operations, hashes, fingerprints, and recorded payloads.
- **Graph Label** (650, 10.5px, 1.35): renderer-safe node names and enforcement state labels.

### Named Rules

**The Workhorse Type Rule.** Keep Inter as the compact interface voice and reserve display scale for the sign-in story; hierarchy comes from disciplined size, weight, and spacing rather than a decorative typeface.

**The Structured Data Rule.** Use monospace only when character alignment or machine-readable structure improves verification, never as a blanket cyber aesthetic.

## Layout

The desktop shell uses a fixed dark navigation rail (238px), a sticky translucent command bar (67px), and a centered content region capped at 1710px with 38px working gutters. Main work areas use compact grids and bordered instruments; the run workspace gives the live evidence route the widest column and keeps the task contract in a narrower secondary column.

At 1200px the rail compresses to 208px and panel density tightens. Around 1080–1000px the run workspace stacks, with secondary instruments temporarily sharing a compact row where space permits. At 760px the shell becomes a 67px icon rail with a 58px command bar, labels and support copy recede, and instruments stack. At 560px overview and tool collections become single-column, run statistics become a bordered 2×2 instrument, and evaluation tables become labeled stacked fields. At 390px evaluation metrics and approval details become single-column.

Spacing is compact and repeated rather than tokenized: 6–8px for control internals, 12–16px for component rhythm, and roughly 20–24px for module padding and section separation. Preserve the implemented density; do not inflate modules into sparse dashboard cards.

**The Grounded Grid Rule.** Use grids only on application ground and true graph or measurement surfaces. A grid is environmental structure here, not a reusable card background.

## Elevation & Depth

Depth is a hybrid of tonal layering, steel borders, inset highlights, and sparse dark shadows. Quiet modules are lifted just enough to separate them from the ground; high-energy glow is reserved for a current semantic state, while the graph owns the strongest luminous depth.

### Shadow Vocabulary

- **Rail Separation** (`10px 0 28px #00000026`): separates the fixed navigation rail without a bright edge.
- **Command Bar Lift** (`0 9px 28px #00000024`): keeps the translucent command bar above scrolling evidence.
- **Module Highlight** (`inset 0 1px #ffffff09`): gives quiet near-black panels a restrained machined edge.
- **Approval Lift** (`0 14px 30px #00000034`): raises the amber decision instrument when explicit operator action is required.
- **Graph Stage** (`0 18px 42px #18243f24`): separates the lineage canvas while leaving route glows dominant.
- **Dialog Focus** (`0 30px 90px #000000ad, inset 0 1px #ffffff10`): isolates modal decisions from the application ground.

### Named Rules

**The Quiet by Default Rule.** Panels earn separation through tone, border, and a restrained inset edge; a strong shadow or glow appears only for a modal, explicit decision, or live graph state.

## Shapes

Controls use gently technical corners (7px), active navigation uses an 8px frame, run instruments use 10px, and primary panels use 12px. The sign-in module reaches 14px, while badges and state capsules are fully pill-shaped. Steel borders stay one pixel and crisp; graph tiles use deeper rounded geometry because they represent the physical route model rather than ordinary UI chrome.

**The Controlled Radius Rule.** Corners soften handling and grouping without becoming bubbly; reserve pills for status, counts, and compact state controls.

## Components

### Buttons

- **Shape:** compact rectangular controls with gently technical corners (7px) and a minimum height of 35px.
- **Primary:** solid Control Cyan with near-black ink, used for the next safe workflow action.
- **Secondary:** a quiet raised graphite fill with a steel border for reversible or supporting actions.
- **Deny / Approve:** red-tinted refusal and amber one-time approval preserve the meaning of enforcement versus operator consent.
- **Hover / Focus:** hover raises contrast without changing meaning; keyboard focus uses a 2px Control Cyan outline with a 3px offset, and active states compress the surface tone.

### Chips

- **Style:** small semantic capsules with a current-color border, dark tonal fill, compact label type, and optional state dot.
- **State:** green means allow or pass, amber means review, red means block or fail, blue means modified, neutral steel means informational, and purple-magenta means locked or contained.

### Cards / Containers

- **Corner Style:** primary modules use 12px corners; run instrumentation uses 10px.
- **Background:** raised graphite gradients or tonal planes, never light cards.
- **Shadow Strategy:** quiet inset highlights and subtle lift; see Elevation & Depth.
- **Border:** one-pixel steel frames and soft dividers establish structure.
- **Internal Padding:** generally 20–24px at desktop density, tightening responsively.

### Inputs / Fields

- **Style:** recessed graphite fill, strong steel border, compact label, and 7px corners.
- **Focus:** the border becomes Control Cyan with a 3px low-alpha cyan wash; the global focus outline remains available to keyboard users.
- **Placeholder / Disabled:** placeholders use `colors.text-3`; disabled contract fields retain readable text and do not rely on reduced opacity.

### Navigation

The rail is fixed and structural. Default items are quiet steel text on transparent ground; hover introduces a shallow graphite plane, while the active item receives a cyan inset edge, a controlled cyan icon glow, and brighter text. At 760px the rail becomes icon-only but preserves the active frame and accessible labels.

### Approval Instrument

The approval card is the explicit decision surface: amber-tinted depth, exact tool/risk/destination evidence, an expiry state, inspectable arguments, and paired deny versus approve-once actions. It must feel urgent enough to notice without borrowing the graph's full glow.

### Data Lineage & Enforcement Graph

The graph is the signature surface and the only place for perspective grid depth, luminous 2.5D nodes, glowing evidence routes, dashed enforcement stops, and ghosted contained destinations. Orange means observed evidence, dotted steel means inferred dependency, red dashed routes mean blocked before execution, and magenta ghosting means intent never reached the destination. Keep keyboard pan, zoom, fit controls, the hidden textual graph description, and the evidence-not-causality note.

### Evaluation and Data Tables

Metrics use quiet raised modules with tabular numbers and semantic result color. Dense tables stay horizontally legible on wide screens, then switch to labeled stacked fields at 560px so category, expected decision, actual outcome, effect, and result remain explicit.

**The State Before Ornament Rule.** Every component treatment must make the operator's next decision, the enforced outcome, or the evidence provenance easier to read before it adds atmosphere.

## Do's and Don'ts

### Do:

- **Do** keep the lineage graph as the sole high-energy surface and let surrounding instruments stay quiet.
- **Do** use the faint grid on application ground and true graph or measurement planes where it reinforces orientation.
- **Do** preserve semantic color meaning across buttons, badges, routes, metrics, approvals, and audit outcomes.
- **Do** use `colors.text-dim` as the lowest metadata tier and `colors.text-3` for placeholders.
- **Do** keep Inter as the compact workhorse and monospace for verifiable machine-shaped data.
- **Do** preserve the 67px icon rail, 2×2 run statistics, single-column tools, and labeled stacked evaluation fields on small screens.
- **Do** honor the 2px cyan focus ring and reduced-motion behavior in every new interactive pattern.

### Don't:

- **Don't** spread glow, perspective grids, pseudo-3D tiles, or neon decoration across ordinary panels.
- **Don't** use signal colors without a real control, evidence, review, enforcement, outcome, or containment meaning.
- **Don't** repurpose magenta for generic emphasis; it is reserved for locked, ghosted, or contained state.
- **Don't** introduce metadata or placeholder text darker than the implemented contrast floor.
- **Don't** replace the dense operator rhythm with oversized marketing cards or decorative display typography.
- **Don't** collapse evaluation or audit evidence into unlabeled values on narrow screens.
