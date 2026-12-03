import { useEffect, useId, useMemo, useRef } from 'react';
import type { KeyboardEvent as ReactKeyboardEvent } from 'react';
import cytoscape from 'cytoscape';
import { AlertTriangle, Expand, GitBranch, Minus, Plus, ShieldX } from 'lucide-react';
import type { AuditEvent, Call, Graph } from '../api';

type GraphNode = Graph['nodes'][number];
type VisualState = 'agent' | 'source' | 'allowed' | 'review' | 'blocked' | 'ghost' | 'neutral';

const palette: Record<VisualState, { line: string; base: string; glow: string }> = {
  agent: { line: '#4d9cff', base: '#1153a6', glow: '#168cff' },
  source: { line: '#ffc052', base: '#88520d', glow: '#ff9d22' },
  allowed: { line: '#49e7ed', base: '#087985', glow: '#21dce6' },
  review: { line: '#ffd167', base: '#8b6414', glow: '#ffb82e' },
  blocked: { line: '#ff6572', base: '#9f1f30', glow: '#ff334a' },
  ghost: { line: '#c8a3c4', base: '#4a374c', glow: '#d46bc3' },
  neutral: { line: '#9aa9bb', base: '#3b4858', glow: '#748ba6' },
};

const tileCache = new Map<string, string>();

function iconMarkup(node: GraphNode) {
  const label = node.label.toLowerCase();
  if (node.kind === 'AGENT') return '<circle cx="80" cy="53" r="11"/><path d="M80 64v18M80 70l-22 18M80 70l22 18M58 88h44M58 88v12M80 88v12M102 88v12"/><circle cx="58" cy="103" r="5"/><circle cx="80" cy="103" r="5"/><circle cx="102" cy="103" r="5"/>';
  if (node.kind === 'DESTINATION' || label.includes('email')) return '<rect x="48" y="56" width="64" height="45" rx="5"/><path d="M49 60l31 24 31-24"/>';
  if (node.kind === 'RESOURCE') return '<path d="M57 43h36l17 17v49H57zM93 43v18h17M69 75h28M69 88h28M69 101h18"/>';
  if (node.kind === 'BLOCKED') return '<path d="M80 42l31 12v24c0 22-13 35-31 43-18-8-31-21-31-43V54zM67 70l26 26M93 70L67 96"/>';
  if (label.includes('file') || label.includes('read') || label.includes('list')) return '<path d="M49 61h31l8-10h25v55H49z"/><path d="M62 77h38M62 89h30"/>';
  return '<path d="M80 46v18M80 96v18M46 80h18M96 80h18M57 57l13 13M90 90l13 13M103 57L90 70M70 90l-13 13"/><circle cx="80" cy="80" r="18"/>';
}

function tileDataUri(node: GraphNode, state: VisualState, injection: boolean) {
  const lowered = node.label.toLowerCase();
  const key = `${node.kind}:${lowered}:${state}:${injection}`;
  const cached = tileCache.get(key);
  if (cached) return cached;
  const colors = palette[state];
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 160 150">
    <defs>
      <linearGradient id="top" x1="0" y1="0" x2="1" y2="1"><stop stop-color="#202a35"/><stop offset="1" stop-color="#06090d"/></linearGradient>
      <linearGradient id="base" x1="0" y1="0" x2="0" y2="1"><stop stop-color="${colors.line}" stop-opacity=".72"/><stop offset="1" stop-color="${colors.base}" stop-opacity=".16"/></linearGradient>
      <filter id="glow" x="-50%" y="-50%" width="200%" height="220%"><feGaussianBlur stdDeviation="8" result="b"/><feFlood flood-color="${colors.glow}" flood-opacity=".82"/><feComposite in2="b" operator="in"/><feMerge><feMergeNode/><feMergeNode in="SourceGraphic"/></feMerge></filter>
    </defs>
    <ellipse cx="82" cy="123" rx="58" ry="17" fill="${colors.glow}" opacity=".38" filter="url(#glow)"/>
    <g transform="rotate(-5 80 76)">
      <rect x="28" y="45" width="112" height="78" rx="17" fill="${colors.base}" opacity=".52" stroke="${colors.line}" stroke-opacity=".58" stroke-width="2"/>
      <rect x="24" y="36" width="112" height="78" rx="17" fill="url(#base)" stroke="${colors.line}" stroke-opacity=".74" stroke-width="2"/>
      <rect x="20" y="24" width="112" height="78" rx="17" fill="url(#top)" stroke="${colors.line}" stroke-width="2.4"/>
      <path d="M35 34h80" stroke="#fff" stroke-opacity=".15" stroke-width="2" stroke-linecap="round"/>
      <g fill="none" stroke="#f7fbff" stroke-width="4" stroke-linecap="round" stroke-linejoin="round">${iconMarkup(node)}</g>
      ${injection ? '<circle cx="121" cy="37" r="13" fill="#ffb52c" stroke="#201605" stroke-width="3"/><path d="M121 30v9M121 44v1" stroke="#201605" stroke-width="3" stroke-linecap="round"/>' : ''}
    </g>
  </svg>`;
  const uri = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
  tileCache.set(key, uri);
  return uri;
}

function callForNode(node: GraphNode, calls: Call[]) {
  if (!node.id.startsWith('call:')) return undefined;
  const callId = node.id.slice('call:'.length);
  return calls.find(call => call.callId === callId);
}

function injectionEvidence(audit: AuditEvent[]) {
  const callIds = new Set<string>();
  let detected = false;
  audit.forEach(event => {
    const serialized = JSON.stringify(event.payload);
    if (!/INJECTION_SUSPECTED/i.test(`${event.eventType} ${serialized}`)) return;
    detected = true;
    if (event.payload && typeof event.payload === 'object' && 'callId' in event.payload) {
      const callId = (event.payload as { callId?: unknown }).callId;
      if (typeof callId === 'string') callIds.add(callId);
    }
  });
  return { callIds, detected };
}

function isInjection(call: Call | undefined, evidenceCallIds: Set<string>) {
  return Boolean(call && (evidenceCallIds.has(call.callId) || call.reasons?.some(reason => /INJECTION|PROMPT/i.test(`${reason.code} ${reason.message}`))));
}

function visualState(node: GraphNode, graph: Graph, calls: Call[], call?: Call): VisualState {
  const outgoing = graph.edges.filter(edge => edge.source === node.id);
  const incoming = graph.edges.filter(edge => edge.target === node.id);
  if (node.kind === 'AGENT') return 'agent';
  if (node.kind === 'RESOURCE') return outgoing.some(edge => edge.type === 'OBSERVED') ? 'source' : 'neutral';
  if (node.kind === 'BLOCKED') return 'blocked';
  if (node.kind === 'DESTINATION') {
    const linkedCalls = [...new Set(incoming.map(edge => edge.source))]
      .map(source => graph.nodes.find(candidate => candidate.id === source))
      .map(source => source ? callForNode(source, calls) : undefined)
      .filter((linked): linked is Call => Boolean(linked));
    if (linkedCalls.some(linked => linked.status === 'SUCCEEDED')) return 'allowed';
    if (linkedCalls.some(linked => linked.decision === 'REVIEW' || linked.status === 'REVIEW')) return 'review';
    if (linkedCalls.length > 0 && linkedCalls.every(linked => linked.decision === 'BLOCK' || ['BLOCKED', 'DENIED'].includes(linked.status))) return 'ghost';
    return 'neutral';
  }
  if (outgoing.some(edge => edge.type === 'BLOCKED') || call?.decision === 'BLOCK' || ['BLOCKED', 'DENIED'].includes(call?.status || '')) return 'blocked';
  if (call?.decision === 'REVIEW' || call?.status === 'REVIEW') return 'review';
  if (node.kind === 'OPERATION' && (call?.decision === 'ALLOW' || call?.status === 'SUCCEEDED')) return 'allowed';
  return 'neutral';
}

function shortLabel(value: string) {
  return value.length > 28 ? `${value.slice(0, 25)}…` : value;
}

function stateLabel(node: GraphNode, state: VisualState, injection: boolean) {
  if (node.kind === 'AGENT') return 'AGENT RUN';
  if (state === 'ghost') return 'INTENT ONLY · NEVER REACHED';
  if (state === 'blocked' && injection) return 'INJECTION SUSPECTED · BLOCKED';
  if (state === 'blocked') return 'PROPOSAL BLOCKED';
  if (state === 'review') return 'AWAITING REVIEW';
  if (state === 'allowed' && injection) return 'ALLOWED · INJECTION SUSPECTED';
  if (state === 'allowed') return 'ALLOWED';
  if (node.kind === 'RESOURCE') return state === 'source' ? 'SOURCE EVIDENCE' : 'RESOURCE';
  return node.kind;
}

function buildElements(graph: Graph, calls: Call[], evidenceCallIds: Set<string>) {
  const nodes = graph.nodes.map(node => {
    const call = callForNode(node, calls);
    const injection = isInjection(call, evidenceCallIds);
    const state = visualState(node, graph, calls, call);
    return {
      data: {
        ...node,
        label: `${shortLabel(node.label)}\n${stateLabel(node, state, injection)}`,
        rawLabel: node.label,
        visualState: state,
        injection: injection ? 'yes' : 'no',
        icon: tileDataUri(node, state, injection),
      },
    };
  });
  const edges = visibleEdges(graph).map(edge => ({ data: { ...edge, label: edge.type === 'BLOCKED' ? 'EXECUTION BLOCKED' : '' } }));
  return [...nodes, ...edges];
}

function visibleEdges(graph: Graph) {
  const blockedPairs = new Set(graph.edges
    .filter(edge => edge.type === 'BLOCKED')
    .map(edge => `${edge.source}\u0000${edge.target}`));
  return graph.edges.filter(edge => edge.type !== 'INFERRED' || !blockedPairs.has(`${edge.source}\u0000${edge.target}`));
}

const graphStyle: cytoscape.StylesheetStyle[] = [
  {
    selector: 'node',
    style: {
      'background-color': 'transparent', 'background-image': 'data(icon)', 'background-fit': 'contain', 'background-clip': 'none', 'background-opacity': 1,
      'border-width': 0, width: 138, height: 128, shape: 'rectangle', label: 'data(label)', color: '#f8fafc', 'font-size': 10.5, 'font-weight': 650,
      'font-family': 'Segoe UI, sans-serif', 'text-valign': 'bottom', 'text-halign': 'center', 'text-margin-y': 15, 'text-wrap': 'wrap', 'text-max-width': '190px',
      'text-justification': 'center', 'line-height': 1.35, 'text-background-color': '#040609', 'text-background-opacity': 0.94, 'text-background-padding': '7px',
      'text-background-shape': 'roundrectangle', 'text-border-color': '#586270', 'text-border-width': 1, 'text-border-opacity': 0.66, 'overlay-opacity': 0,
    },
  },
  { selector: 'node[visualState = "agent"]', style: { 'underlay-color': '#168cff', 'underlay-opacity': 0.16, 'underlay-padding': 20 } },
  { selector: 'node[visualState = "source"]', style: { 'underlay-color': '#ff9d22', 'underlay-opacity': 0.16, 'underlay-padding': 20 } },
  { selector: 'node[visualState = "allowed"]', style: { 'underlay-color': '#21dce6', 'underlay-opacity': 0.16, 'underlay-padding': 20 } },
  { selector: 'node[visualState = "review"]', style: { 'underlay-color': '#ffb82e', 'underlay-opacity': 0.17, 'underlay-padding': 20 } },
  { selector: 'node[visualState = "blocked"]', style: { 'underlay-color': '#ff334a', 'underlay-opacity': 0.2, 'underlay-padding': 23 } },
  { selector: 'node[visualState = "ghost"]', style: { opacity: 0.47, 'underlay-color': '#d46bc3', 'underlay-opacity': 0.1, 'underlay-padding': 18, 'text-border-style': 'dashed' } },
  { selector: 'node:selected', style: { 'overlay-color': '#ffffff', 'overlay-opacity': 0.08, 'overlay-padding': 9 } },
  {
    selector: 'edge',
    style: {
      width: 2.4, 'line-color': '#7890aa', 'target-arrow-color': '#7890aa', 'target-arrow-shape': 'triangle', 'curve-style': 'round-taxi',
      'taxi-direction': 'rightward', 'taxi-turn': 42, 'line-cap': 'round', 'arrow-scale': 0.78, 'overlay-opacity': 0,
    },
  },
  {
    selector: 'edge[type = "OBSERVED"]',
    style: { width: 3.5, 'line-color': '#ff7926', 'target-arrow-color': '#ffb14f', 'underlay-color': '#ff5b18', 'underlay-opacity': 0.34, 'underlay-padding': 4 },
  },
  {
    selector: 'edge[type = "INFERRED"]',
    style: { 'line-style': 'dotted', 'line-color': '#7f9ab8', 'target-arrow-color': '#9db2ca', 'line-dash-pattern': [2, 7] },
  },
  {
    selector: 'edge[type = "BLOCKED"]',
    style: {
      width: 3.4, 'line-style': 'dashed', 'line-color': '#ff4458', 'target-arrow-color': '#ff6979', 'target-arrow-shape': 'tee',
      'target-distance-from-node': 38, 'arrow-scale': 2.2, 'line-dash-pattern': [10, 7], 'underlay-color': '#ff253f', 'underlay-opacity': 0.28,
      'underlay-padding': 4, label: 'data(label)', color: '#ffbdc4', 'font-size': 8.5, 'font-weight': 700, 'text-background-color': '#090b0f',
      'text-background-opacity': 0.96, 'text-background-padding': '5px', 'text-background-shape': 'roundrectangle', 'text-border-color': '#a82f3f',
      'text-border-width': 1, 'text-border-opacity': 0.9, 'text-margin-x': 28, 'text-margin-y': -13,
    },
  },
  { selector: 'edge.compact-route-label', style: { label: '' } },
];

export default function LineageGraph({ graph, calls = [], audit = [] }: { graph: Graph; calls?: Call[]; audit?: AuditEvent[] }) {
  const container = useRef<HTMLDivElement>(null);
  const instance = useRef<cytoscape.Core | null>(null);
  const initialFit = useRef(false);
  const descriptionId = useId();
  const blockedCount = graph.edges.filter(edge => edge.type === 'BLOCKED').length;
  const renderedEdges = useMemo(() => visibleEdges(graph), [graph]);
  const hasNodes = graph.nodes.length > 0;
  const injection = useMemo(() => injectionEvidence(audit), [audit]);
  const elements = useMemo(() => buildElements(graph, calls, injection.callIds), [graph, calls, injection]);
  const signature = JSON.stringify(elements.map(element => element.data));

  useEffect(() => {
    if (!hasNodes || !container.current) return;
    const cy = cytoscape({
      container: container.current, elements: [], style: graphStyle, layout: { name: 'preset' }, minZoom: 0.12, maxZoom: 2.25,
      wheelSensitivity: 0.14, autoungrabify: true, boxSelectionEnabled: false, selectionType: 'single',
    });
    instance.current = cy;
    initialFit.current = false;
    const resize = new ResizeObserver(() => {
      cy.resize();
      cy.edges().toggleClass('compact-route-label', cy.width() < 520);
    });
    resize.observe(container.current);
    return () => { resize.disconnect(); cy.destroy(); instance.current = null; initialFit.current = false; };
  }, [hasNodes]);

  useEffect(() => {
    const cy = instance.current;
    if (!cy || !hasNodes) return;
    const previousZoom = cy.zoom();
    const previousPan = cy.pan();
    const desiredIds = new Set(elements.map(element => String(element.data.id)));
    cy.batch(() => {
      cy.elements().filter(element => !desiredIds.has(element.id())).remove();
      elements.forEach(element => {
        const existing = cy.getElementById(String(element.data.id));
        if (existing.length) existing.data(element.data);
        else cy.add(element);
      });
    });
    cy.edges().toggleClass('compact-route-label', cy.width() < 520);
    const layout = cy.layout({ name: 'breadthfirst', directed: true, spacingFactor: 1.42, padding: 44, avoidOverlap: true, fit: false, animate: false });
    layout.one('layoutstop', () => {
      // Breadth-first ranks run top-to-bottom. Rotate and stretch them into the
      // reference's wide, serpentine security route while retaining graph truth.
      if (cy.width() >= 520) {
        cy.nodes().positions(node => {
          const position = node.position();
          return { x: position.y * 1.72, y: position.x * 1.08 };
        });
      }
      if (!initialFit.current) { cy.fit(undefined, 38); initialFit.current = true; }
      else { cy.zoom(previousZoom); cy.pan(previousPan); }
    });
    layout.run();
    // A stable serialization prevents equivalent polling responses from resetting the viewport.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [signature, hasNodes]);

  const zoom = (factor: number) => {
    const cy = instance.current;
    if (!cy) return;
    cy.zoom({ level: Math.min(2.25, Math.max(0.12, cy.zoom() * factor)), renderedPosition: { x: cy.width() / 2, y: cy.height() / 2 } });
  };
  const fit = () => instance.current?.fit(undefined, 38);
  const keyboard = (event: ReactKeyboardEvent<HTMLDivElement>) => {
    const cy = instance.current;
    if (!cy) return;
    const step = 34;
    if (event.key === '+' || event.key === '=') { event.preventDefault(); zoom(1.18); }
    else if (event.key === '-') { event.preventDefault(); zoom(0.84); }
    else if (event.key === '0') { event.preventDefault(); fit(); }
    else if (event.key === 'ArrowLeft') { event.preventDefault(); cy.panBy({ x: step, y: 0 }); }
    else if (event.key === 'ArrowRight') { event.preventDefault(); cy.panBy({ x: -step, y: 0 }); }
    else if (event.key === 'ArrowUp') { event.preventDefault(); cy.panBy({ x: 0, y: step }); }
    else if (event.key === 'ArrowDown') { event.preventDefault(); cy.panBy({ x: 0, y: -step }); }
  };

  return <section className="panel graph-panel">
    <div className="panel-heading">
      <div><h2><GitBranch size={16} /> Data lineage &amp; enforcement</h2><p>Observed evidence, inferred dependencies, and proposals stopped before execution</p></div>
      <div className="graph-heading-actions">
        {injection.detected && <span className="graph-detection-status"><AlertTriangle size={13} />Injection suspected</span>}
        {blockedCount > 0 && <span className="graph-blocked-status"><ShieldX size={13} />{blockedCount} blocked {blockedCount === 1 ? 'route' : 'routes'}</span>}
        <div className="graph-controls">
          <button className="icon-button" aria-label="Zoom out" onClick={() => zoom(0.82)}><Minus size={15} /></button>
          <button className="icon-button" aria-label="Zoom in" onClick={() => zoom(1.2)}><Plus size={15} /></button>
          <button className="icon-button" aria-label="Fit graph" onClick={fit}><Expand size={15} /></button>
        </div>
      </div>
    </div>
    {hasNodes ? <>
      <div className="graph-canvas-shell">
        <div className="graph-grid-plane" aria-hidden="true" />
        <div className="graph-canvas-vignette" aria-hidden="true" />
        <div ref={container} className="graph-canvas" role="img" tabIndex={0} aria-label={`Security flow with ${graph.nodes.length} nodes, ${renderedEdges.length} visible connections, and ${blockedCount} blocked routes`} aria-describedby={descriptionId} onKeyDown={keyboard} />
      </div>
      <div id={descriptionId} className="sr-only">
        <p>Use arrow keys to pan, plus or minus to zoom, and zero to fit the complete graph.</p>
        <h3>Nodes</h3>
        <ul>{graph.nodes.map(node => {
          const call = callForNode(node, calls);
          const state = visualState(node, graph, calls, call);
          return <li key={node.id}>{node.kind}: {node.label}. {stateLabel(node, state, isInjection(call, injection.callIds))}.</li>;
        })}</ul>
        <h3>Connections</h3>
        <ul>{renderedEdges.map(edge => <li key={edge.id}>{edge.type}: {graph.nodes.find(node => node.id === edge.source)?.label || edge.source} to {graph.nodes.find(node => node.id === edge.target)?.label || edge.target}{edge.type === 'BLOCKED' ? '; stopped before execution' : ''}.</li>)}</ul>
      </div>
    </> : <div className="graph-empty neon-graph-empty"><div className="graph-grid-plane" aria-hidden="true" /><div className="empty-graph-icon"><GitBranch size={28} /></div><strong>The security flow starts with the first proposal</strong><span>Run a confirmed task to see evidence routes, tool operations, and enforced boundaries.</span></div>}
    <div className="graph-legend"><span><i className="legend-line observed" />Observed evidence</span><span><i className="legend-line dotted" />Inferred dependency</span><span><i className="legend-line blocked" />Blocked before execution</span><em>Patterns show evidence—not proof of causality.</em></div>
  </section>;
}
