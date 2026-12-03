import { useEffect, useState } from 'react';
import { Check, Clock3, ShieldAlert, X } from 'lucide-react';
import { api, messageOf, pretty } from '../api';
import type { Approval } from '../api';

function Remaining({ expiresAt }: { expiresAt: string }) {
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const timer = window.setInterval(() => setNow(Date.now()), 1000); return () => clearInterval(timer); }, []);
  const seconds = Math.max(0, Math.floor((new Date(expiresAt).getTime() - now) / 1000));
  return <span className={`expiry ${seconds < 30 ? 'urgent' : ''}`}><Clock3 size={12} />{seconds ? `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')} remaining` : 'Expired'}</span>;
}

export default function ApprovalCards({ runId, approvals, onChanged, onError }: { runId: string; approvals: Approval[]; onChanged: () => Promise<void>; onError: (message: string) => void }) {
  const [busy, setBusy] = useState<string | null>(null);
  const pending = approvals.filter(item => ['PENDING', 'WAITING', 'REVIEW'].includes(item.status));
  const resolve = async (id: string, approve: boolean) => {
    setBusy(id);
    try { await api(`/runs/${runId}/approvals/${id}`, { method: 'POST', body: JSON.stringify({ approve }) }); await onChanged(); }
    catch (error) { onError(messageOf(error)); }
    finally { setBusy(null); }
  };
  if (!pending.length) return null;
  return <section className="approvals-area" aria-label="Pending approvals">{pending.map(item => <article className="approval-card" key={item.id}>
    <div className="approval-top"><div className="approval-icon"><ShieldAlert size={21} /></div><div><span className="approval-alert-label">Decision required</span><h2>Review this operation</h2></div><Remaining expiresAt={item.expiresAt} /></div>
    <div className="approval-details"><div><span>Tool</span><code>{item.toolKey}</code></div><div><span>Risk</span><strong>{item.riskLevel}</strong></div><div><span>Destination</span><strong>{item.preview?.destinations?.join(', ') || 'No outbound destination'}</strong></div></div>
    <p className="approval-effect">{item.preview?.summary || 'No preview available. Review the parameters carefully.'}</p>
    <ul className="reason-list">{(item.reasons || []).map((reason, index) => <li key={`${reason.code}-${index}`}>{reason.message}</li>)}</ul>
    <details className="argument-details"><summary>Inspect exact arguments and preview state</summary><pre>{pretty(item.arguments)}</pre><p className="muted small">State version: <code>{item.preview?.stateVersion || 'Unavailable'}</code></p>{item.preview?.resources?.length ? <pre>{pretty(item.preview.resources)}</pre> : null}</details>
    <div className="approval-footer"><span><LockNote />Single use · exact operation only</span><div><button className="button deny" disabled={busy !== null} onClick={() => void resolve(item.id, false)}><X size={15} />Deny</button><button className="button approve" disabled={busy !== null || new Date(item.expiresAt).getTime() <= Date.now()} onClick={() => void resolve(item.id, true)}><Check size={15} />{busy === item.id ? 'Submitting…' : 'Approve once'}</button></div></div>
  </article>)}</section>;
}
function LockNote() { return <svg width="11" height="12" viewBox="0 0 11 12" aria-hidden="true"><path d="M3 5V3a2.5 2.5 0 0 1 5 0v2M2 5h7v6H2z" fill="none" stroke="currentColor" strokeWidth="1.2" /></svg>; }
