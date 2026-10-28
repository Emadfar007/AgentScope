import { useEffect, useRef } from 'react';
import cytoscape from 'cytoscape';
import { Expand, GitBranch, Minus, Plus } from 'lucide-react';
import type { Graph } from '../api';

export default function LineageGraph({ graph }: { graph: Graph }) {
  const container = useRef<HTMLDivElement>(null);
  const instance = useRef<cytoscape.Core | null>(null);
  const signature = JSON.stringify(graph);

  useEffect(() => {
    if (!container.current || !graph.nodes.length) return;
    const cy = cytoscape({
      container: container.current,
      elements: [
        ...graph.nodes.map(node => ({ data: { ...node } })),
        ...graph.edges.map(edge => ({ data: { ...edge } })),
      ],
      style: [
        { selector: 'node', style: { 'background-color': '#eef0ff', 'border-color': '#c5c9ee', 'border-width': 1.5, width: 46, height: 46, label: 'data(label)', color: '#475569', 'font-size': 10, 'font-family': 'Segoe UI, sans-serif', 'text-valign': 'bottom', 'text-margin-y': 11, 'text-wrap': 'wrap', 'text-max-width': '130px' } },
        { selector: 'node[kind = "AGENT"]', style: { 'background-color': '#5963d9', 'border-color': '#5963d9', color: '#374151', shape: 'round-rectangle', width: 58, height: 48 } },
        { selector: 'node[kind = "RESOURCE"]', style: { 'background-color': '#e4f4f2', 'border-color': '#8bc9bf', shape: 'round-rectangle' } },
        { selector: 'node[kind = "DESTINATION"]', style: { 'background-color': '#fff0ea', 'border-color': '#efbaa2', shape: 'diamond', width: 52, height: 52 } },
        { selector: 'edge', style: { width: 1.8, 'line-color': '#aab3c5', 'target-arrow-color': '#aab3c5', 'target-arrow-shape': 'triangle', 'curve-style': 'bezier', 'arrow-scale': 0.8 } },
        { selector: 'edge[type = "INFERRED"]', style: { 'line-style': 'dotted', 'line-color': '#8a91bf', 'target-arrow-color': '#8a91bf' } },
        { selector: 'edge[type = "BLOCKED"]', style: { 'line-style': 'dashed', 'line-color': '#dc6565', 'target-arrow-color': '#dc6565', label: 'blocked', color: '#bf4545', 'font-size': 9, 'text-background-color': '#fff', 'text-background-opacity': 1, 'text-background-padding': '3px', 'text-margin-y': -10 } },
      ],
      layout: { name: 'breadthfirst', directed: true, spacingFactor: 1.45, padding: 45, avoidOverlap: true },
      minZoom: 0.25, maxZoom: 2, wheelSensitivity: 0.15,
    });
    instance.current = cy;
    const resize = new ResizeObserver(() => { cy.resize(); cy.fit(undefined, 42); });
    resize.observe(container.current);
    return () => { resize.disconnect(); cy.destroy(); instance.current = null; };
    // A stable serialization prevents resetting the viewport on equivalent polling responses.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [signature]);

  return <section className="panel graph-panel">
    <div className="panel-heading"><div><h2><GitBranch size={16} /> Data lineage</h2><p>Sources, operations, and destinations in this run</p></div><div className="graph-controls"><button className="icon-button" aria-label="Zoom out" onClick={() => instance.current?.zoom((instance.current.zoom()) * 0.8)}><Minus size={15} /></button><button className="icon-button" aria-label="Zoom in" onClick={() => instance.current?.zoom((instance.current.zoom()) * 1.2)}><Plus size={15} /></button><button className="icon-button" aria-label="Fit graph" onClick={() => instance.current?.fit(undefined, 42)}><Expand size={15} /></button></div></div>
    {graph.nodes.length ? <div ref={container} className="graph-canvas" role="img" aria-label={`Data lineage graph with ${graph.nodes.length} nodes and ${graph.edges.length} edges`} /> : <div className="graph-empty"><div className="empty-graph-icon"><GitBranch size={28} /></div><strong>The story starts with the first call</strong><span>Run a confirmed task to see its data connections here.</span></div>}
    <div className="graph-legend"><span><i className="legend-line" />Content match</span><span><i className="legend-line dotted" />Inferred dependency</span><span><i className="legend-line blocked" />Blocked proposal</span></div>
  </section>;
}
