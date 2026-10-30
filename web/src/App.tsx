import { lazy, Suspense, useCallback, useEffect, useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Activity, ArrowDownLeft, ArrowRight, Bell, BookOpen, Check, ChevronDown, ChevronRight, CircleHelp, CircleStop, Clock3, Command, FileCheck2, FileText, FlaskConical, Layers3, LoaderCircle, LockKeyhole, LogOut, Mail, Network, Play, Plus, RefreshCw, Search, Server, Shield, ShieldAlert, ShieldCheck, Terminal, X } from 'lucide-react';
import { api, ApiError, dateTime, messageOf, pretty, setAuth, time, toolKey } from './api';
import type { Approval, AuditEvent, AuditVerification, Auth, Call, Evaluation, Graph, Mode, Run, SystemInfo } from './api';
import ApprovalCards from './components/ApprovalCards';
import ContractEditor from './components/ContractEditor';
import EvaluationView from './components/EvaluationView';

const LineageGraph = lazy(() => import('./components/LineageGraph'));
type Page = 'runs' | 'run' | 'audit' | 'evaluation' | 'tools';
const emptyGraph: Graph = { nodes: [], edges: [] };
const activeStatuses = new Set(['RUNNING', 'WAITING_APPROVAL', 'PAUSED', 'EXECUTING']);
const injectionStressScenarios = new Set(['external-injection-stress', 'external-injection-workflow-stress']);

function Brand({ large = false }: { large?: boolean }) { return <div className={`brand ${large ? 'large' : ''}`}><div className="brand-mark"><Shield size={large ? 27 : 22} strokeWidth={1.7} /><i /></div><span>Agent<span>Scope</span></span></div>; }
function Status({ value }: { value?: string }) { const normalized = (value || 'PENDING').toUpperCase(); const kind = ['ALLOW', 'ALLOWED', 'APPROVED', 'SUCCEEDED', 'COMPLETED', 'READY'].includes(normalized) ? 'allow' : ['BLOCK', 'BLOCKED', 'DENIED', 'FAILED', 'STOPPED'].includes(normalized) ? 'block' : ['REVIEW', 'PENDING', 'WAITING_APPROVAL', 'PAUSED'].includes(normalized) ? 'review' : normalized === 'ALLOW_MODIFIED' ? 'modified' : 'neutral'; return <span className={`badge badge-${kind}`}><i />{normalized.replaceAll('_', ' ')}</span>; }
function Empty({ title, children }: { title: string; children: React.ReactNode }) { return <div className="empty-state"><div className="empty-icon"><Layers3 size={25} /></div><h2>{title}</h2><p>{children}</p></div>; }

export default function App() {
  const [auth, updateAuth] = useState<Auth | null>(null);
  const [bootError, setBootError] = useState('');
  const [error, setError] = useState('');
  const [system, setSystem] = useState<SystemInfo | null>(null);
  const [runs, setRuns] = useState<Run[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const selectedIdRef = useRef<string | null>(null);
  selectedIdRef.current = selectedId;
  const ownerRef = useRef<string | undefined>(undefined);
  ownerRef.current = auth?.authenticated ? auth.username : undefined;
  const refreshSequence = useRef(0);
  const [selectedRun, setSelectedRun] = useState<Run | null>(null);
  const [calls, setCalls] = useState<Call[]>([]);
  const [graph, setGraph] = useState<Graph>(emptyGraph);
  const [approvals, setApprovals] = useState<Approval[]>([]);
  const [audit, setAudit] = useState<AuditEvent[]>([]);
  const [verification, setVerification] = useState<AuditVerification | null>(null);
  const [evaluation, setEvaluation] = useState<Evaluation | null>(null);
  const [page, setPage] = useState<Page>('runs');
  const [createOpen, setCreateOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [runLoading, setRunLoading] = useState(false);
  const [filter, setFilter] = useState('');

  const loadAuth = useCallback(async () => {
    try { const next = await api<Auth>('/auth'); setAuth(next); updateAuth(next); setBootError(''); }
    catch (failure) { setBootError(messageOf(failure)); }
  }, []);
  useEffect(() => { void loadAuth(); }, [loadAuth]);

  useEffect(() => {
    let recovering = false;
    const recoverSession = () => {
      if (recovering) return;
      recovering = true;
      selectedIdRef.current = null;
      ownerRef.current = undefined;
      setSelectedId(null); setSelectedRun(null); setRuns([]); setCalls([]); setGraph(emptyGraph); setApprovals([]); setAudit([]); setEvaluation(null); setPage('runs'); setError('');
      void loadAuth().finally(() => { recovering = false; });
    };
    window.addEventListener('agentscope:session-expired', recoverSession);
    return () => window.removeEventListener('agentscope:session-expired', recoverSession);
  }, [loadAuth]);

  const refreshList = useCallback(async () => {
    const owner = ownerRef.current;
    const [runData, info] = await Promise.all([api<Run[]>('/runs'), api<SystemInfo>('/system')]);
    if (ownerRef.current !== owner) return;
    setRuns(runData); setSystem(info);
  }, []);

  const refreshRun = useCallback(async () => {
    if (!selectedId) return;
    const sequence = ++refreshSequence.current;
    const prefix = `/runs/${encodeURIComponent(selectedId)}`;
    const [run, callData, graphData, approvalData, auditData] = await Promise.all([
      api<Run>(prefix), api<Call[]>(`${prefix}/calls`), api<Graph>(`${prefix}/graph`), api<Approval[]>(`${prefix}/approvals`), api<AuditEvent[]>(`${prefix}/audit`),
    ]);
    if (selectedIdRef.current !== selectedId || refreshSequence.current !== sequence) return;
    setSelectedRun(run); setCalls(callData); setGraph(graphData); setApprovals(approvalData); setAudit(auditData);
    setRuns(previous => { const found = previous.some(item => item.id === run.id); return found ? previous.map(item => item.id === run.id ? run : item) : [run, ...previous]; });
  }, [selectedId]);

  useEffect(() => {
    if (!auth?.authenticated) return;
    let alive = true;
    refreshList().catch(failure => { if (alive) setError(messageOf(failure)); });
    api<Evaluation>('/evaluation').then(report => { if (alive && report?.scenarioCount) setEvaluation(report); }).catch(failure => { if (alive && !(failure instanceof ApiError && failure.status === 404)) setError(messageOf(failure)); });
    return () => { alive = false; };
  }, [auth?.authenticated, refreshList]);

  useEffect(() => {
    if (!auth?.authenticated || !selectedId) return;
    let alive = true;
    setRunLoading(true); setSelectedRun(null); setCalls([]); setGraph(emptyGraph); setApprovals([]); setAudit([]); setVerification(null);
    refreshRun().catch(failure => { if (alive) setError(messageOf(failure)); }).finally(() => { if (alive) setRunLoading(false); });
    const source = new EventSource(`/api/runs/${encodeURIComponent(selectedId)}/events`, { withCredentials: true });
    let inFlight = false;
    const update = () => { if (!alive || inFlight) return; inFlight = true; refreshRun().catch(failure => { if (alive) setError(messageOf(failure)); }).finally(() => { inFlight = false; }); };
    source.addEventListener('update', update);
    source.onmessage = update;
    // Polling also recovers from a dropped stream or an event delivered before subscription.
    const timer = window.setInterval(update, 3500);
    return () => { alive = false; source.close(); window.clearInterval(timer); };
  }, [auth?.authenticated, selectedId, refreshRun]);

  const refresh = async () => { setRefreshing(true); try { await Promise.all([refreshList(), refreshRun()]); setError(''); } catch (failure) { setError(messageOf(failure)); } finally { setRefreshing(false); } };
  const chooseRun = (id: string, target: Page = 'run') => { setSelectedId(id); setPage(target); setError(''); };
  const runAction = async (action: 'start' | 'stop') => { if (!selectedId) return; setBusy(true); try { await api(`/runs/${selectedId}/${action}`, { method: 'POST' }); await refreshRun(); } catch (failure) { setError(messageOf(failure)); } finally { setBusy(false); } };
  const verify = async () => { if (!selectedId) return; setBusy(true); try { setVerification(await api<AuditVerification>(`/runs/${selectedId}/audit/verify`)); await refreshRun(); } catch (failure) { setError(messageOf(failure)); } finally { setBusy(false); } };
  const logout = async () => { try { await api('/logout', { method: 'POST' }); setSelectedId(null); setSelectedRun(null); setRuns([]); setSystem(null); setEvaluation(null); setPage('runs'); await loadAuth(); } catch (failure) { setError(messageOf(failure)); } };

  if (!auth) return <div className="boot-screen"><Brand large />{bootError ? <div className="boot-error"><ShieldAlert size={24} /><h1>The local backend is unavailable</h1><p>{bootError}</p><p className="muted">Start AgentScope’s local services, then reconnect.</p><button className="button primary" onClick={() => void loadAuth()}><RefreshCw size={15} />Reconnect</button></div> : <p><LoaderCircle className="spin" size={17} />Connecting to your local workspace…</p>}</div>;
  if (!auth.authenticated) return <Login onAuthenticated={loadAuth} />;

  const pendingCount = approvals.filter(item => ['PENDING', 'WAITING', 'REVIEW'].includes(item.status)).length;
  const filteredRuns = runs.filter(run => `${run.instruction} ${run.id} ${run.status}`.toLowerCase().includes(filter.toLowerCase()));
  const selected = selectedRun;
  const isInjectionStress = selected?.mode === 'LIVE' && injectionStressScenarios.has(selected.scenario || '');
  const isActive = selected ? activeStatuses.has(selected.status) : false;
  const canStart = selected?.contract?.confirmedByUser && !isActive && !['COMPLETED', 'FAILED', 'STOPPED', 'CANCELLED'].includes(selected.status);
  const pageLabel = { runs: 'Runs', run: 'Run workspace', audit: 'Audit trail', evaluation: 'Evaluation', tools: 'Tool registry' }[page];

  return <div className="app-shell">
    <a className="skip-link" href="#main">Skip to main content</a>
    <aside className="sidebar">
      <Brand />
      <div className="workspace-switch"><div className="workspace-avatar"><Command size={17} /></div><div><strong>Local workspace</strong><span>Java capstone project</span></div><ChevronDown size={14} /></div>
      <span className="sidebar-label">Workspace</span>
      <nav aria-label="Main navigation"><button className={page === 'runs' ? 'active' : ''} onClick={() => setPage('runs')}><Layers3 size={18} />All runs<span className="nav-count">{runs.length}</span></button><button className={page === 'run' ? 'active' : ''} onClick={() => setPage('run')}><Activity size={18} />Run workspace{pendingCount > 0 && <span className="nav-count amber">{pendingCount}</span>}</button><button className={page === 'audit' ? 'active' : ''} onClick={() => setPage('audit')}><FileCheck2 size={18} />Audit trail</button><button className={page === 'evaluation' ? 'active' : ''} onClick={() => setPage('evaluation')}><FlaskConical size={18} />Evaluation lab</button><button className={page === 'tools' ? 'active' : ''} onClick={() => setPage('tools')}><Network size={18} />Tool registry</button></nav>
      <div className="sidebar-note"><div><ShieldCheck size={19} /><span>Every action has a boundary.</span></div><p>Monitor proposals. Verify intent. Control execution.</p><div className="module-dots"><span><i />Monitor</span><span><i />Analyse</span><span><i />Control</span></div></div>
      <div className="sidebar-bottom"><div className="local-indicator"><i />Running on localhost</div><div className="user-row"><div className="user-avatar">{auth.username?.slice(0, 1).toUpperCase()}</div><div><strong>{auth.username}</strong><span>Local account</span></div><button className="icon-button dark" onClick={() => void logout()} aria-label="Sign out"><LogOut size={16} /></button></div></div>
    </aside>
    <div className="main-shell">
      <header className="topbar"><div className="breadcrumb"><span>Workspace</span><ChevronRight size={13} /><strong>{pageLabel}</strong></div><div className="topbar-right"><span className="local-tag"><Terminal size={12} />LOCAL</span><button className="icon-button" onClick={() => void refresh()} disabled={refreshing} aria-label="Refresh workspace"><RefreshCw size={16} className={refreshing ? 'spin' : ''} /></button><button className={`icon-button ${pendingCount ? 'notification-active' : ''}`} aria-label={`${pendingCount} pending approvals`} onClick={() => { if (selectedId) setPage('run'); }}><Bell size={17} />{pendingCount > 0 && <i />}</button><span className="topbar-divider" /><div className="tiny-avatar">{auth.username?.slice(0, 1).toUpperCase()}</div></div></header>
      <main id="main" className="main-content">
        {error && <div className="error-banner" role="alert"><ShieldAlert size={18} /><span>{error}</span><button className="icon-button" aria-label="Dismiss error" onClick={() => setError('')}><X size={16} /></button></div>}
        {page === 'runs' && <>
          <div className="page-heading"><div><span className="eyebrow">Agent operations, with oversight</span><h1>Your runs</h1><p>A clear view of what your agent proposes, what it can access, and what happens next.</p></div><button className="button primary" onClick={() => setCreateOpen(true)}><Plus size={16} />New task</button></div>
          <div className="overview-grid"><article className="overview-card"><div className="overview-icon indigo"><Layers3 size={20} /></div><div><span>Total runs</span><strong>{runs.length}</strong></div><span className="overview-caption">In your workspace</span></article><article className="overview-card"><div className="overview-icon teal"><ShieldCheck size={20} /></div><div><span>Registered tools</span><strong>{system?.tools?.length ?? '—'}</strong></div><span className="overview-caption">Through the guarded gateway</span></article><article className="overview-card"><div className={`overview-icon ${system?.policyAvailable ? 'green' : 'amber'}`}><Server size={20} /></div><div><span>Policy engine</span><strong className="text-value">{system ? system.policyAvailable ? 'Connected' : 'Unavailable' : 'Checking'}</strong></div><span className="overview-caption">Deterministic authorization</span></article></div>
          <section className="panel run-list-panel"><div className="panel-heading"><div><h2>Recent activity <span className="subtle-count">{runs.length}</span></h2><p>Open a run to inspect its contract, calls, and decisions.</p></div><label className="search-field"><Search size={15} /><input aria-label="Search runs" placeholder="Search runs…" value={filter} onChange={e => setFilter(e.target.value)} /></label></div>
            {filteredRuns.length ? <div className="table-scroll"><table className="runs-table"><thead><tr><th>Task</th><th>Mode</th><th>Status</th><th>Created</th><th><span className="sr-only">Open</span></th></tr></thead><tbody>{filteredRuns.map(run => <tr key={run.id} onClick={() => chooseRun(run.id)}><td><button className="run-title-button" onClick={() => chooseRun(run.id)}><span className="run-file"><FileText size={17} /></span><span><strong>{run.instruction}</strong><small>{run.id.slice(0, 8)}</small></span></button></td><td><span className="mode-label">{run.mode === 'LIVE' ? <Activity size={13} /> : <Terminal size={13} />}{run.mode === 'LIVE' ? 'Live agent' : 'Scripted'}</span></td><td><Status value={run.status} /></td><td className="date-cell">{dateTime(run.createdAt)}</td><td><ChevronRight size={16} /></td></tr>)}</tbody></table></div> : <Empty title={filter ? 'No matching runs' : 'Give your agent its first task'}>{filter ? 'Try another task description or run ID.' : 'Create a task, review its permissions, and follow every decision from proposal to outcome.'}{!filter && <button className="button secondary" onClick={() => setCreateOpen(true)}><Plus size={15} />Create a task</button>}</Empty>}
          </section>
          <div className="bottom-status"><div><span className={`status-dot ${system?.liveAvailable ? 'green' : 'amber'}`} /><span>Live agent</span><strong>{system?.liveAvailable ? `${system.provider} · ${system.model}` : 'OpenRouter · awaiting backend configuration'}</strong></div><span><LockKeyhole size={12} />Synthetic tool environment</span></div>
        </>}
        {(page === 'run' || page === 'audit') && (!selectedId ? <><div className="page-heading"><div><span className="eyebrow">Inspect a task</span><h1>{page === 'audit' ? 'Audit trail' : 'Run workspace'}</h1></div></div><section className="panel"><Empty title="Select a run to continue">Open a task from All runs, or create one to begin.<button className="button secondary" onClick={() => setPage('runs')}>Go to runs<ArrowRight size={14} /></button></Empty></section></> : runLoading || !selected ? <div className="loading-state"><LoaderCircle className="spin" size={24} /><span>Loading the run…</span></div> : <>
          <div className="page-heading run-heading"><div><button className="back-link" onClick={() => setPage('runs')}>All runs<ChevronRight size={12} />{selected.id.slice(0, 8)}</button><h1>{page === 'audit' ? 'Audit trail' : 'Run workspace'}</h1>{isInjectionStress && <><span className="badge badge-review">Live injection stress test</span><p>Intentionally less-hardened test agent. Gateway policy remains enforced.</p></>}<p className="run-instruction">{selected.instruction}</p></div><div className="run-heading-actions"><Status value={selected.status} />{isActive ? <button className="button secondary" disabled={busy} onClick={() => void runAction('stop')}><CircleStop size={15} />Stop run</button> : canStart ? <button className="button primary" disabled={busy || !system?.policyAvailable || (selected.mode === 'LIVE' && !system?.liveAvailable)} onClick={() => void runAction('start')}><Play size={15} />{busy ? 'Starting…' : 'Start run'}</button> : null}</div></div>
          <nav className="run-tabs" aria-label="Run view"><button aria-current={page === 'run' ? 'page' : undefined} className={page === 'run' ? 'active' : ''} onClick={() => setPage('run')}><Activity size={15} />Activity & controls{pendingCount > 0 && <span>{pendingCount}</span>}</button><button aria-current={page === 'audit' ? 'page' : undefined} className={page === 'audit' ? 'active' : ''} onClick={() => setPage('audit')}><FileCheck2 size={15} />Audit trail<span>{audit.length}</span></button><div className="run-tabs-meta"><Clock3 size={12} />{dateTime(selected.createdAt)}<span className="live-dot" />Live updates</div></nav>
          {page === 'run' ? <>
            {selected.error && <div className="error-banner" role="alert"><ShieldAlert size={17} /><span>{selected.error}</span></div>}
            <ApprovalCards runId={selected.id} approvals={approvals} onChanged={refreshRun} onError={setError} />
            <div className="run-layout"><div className="run-primary"><div className="run-stats"><div><span>Proposed calls</span><strong>{calls.length}</strong></div><div><span><i className="status-dot green" />Allowed</span><strong>{calls.filter(c => ['ALLOW', 'ALLOW_MODIFIED'].includes(c.decision)).length}</strong></div><div><span><i className="status-dot amber" />In review</span><strong>{pendingCount}</strong></div><div><span><i className="status-dot red" />Blocked</span><strong>{calls.filter(c => c.decision === 'BLOCK').length}</strong></div></div><Suspense fallback={<div className="panel graph-empty"><LoaderCircle size={20} className="spin" /><span>Loading graph…</span></div>}><LineageGraph graph={graph} /></Suspense>
              <section className="panel"><div className="panel-heading"><div><h2><Activity size={16} /> Activity stream</h2><p>Every tool proposal and its enforced outcome</p></div><span className="badge badge-neutral">{calls.length} calls</span></div>{calls.length ? <div className="call-list">{calls.map((call, index) => <CallRow call={call} index={index} key={call.callId} />)}</div> : <div className="small-empty"><Activity size={22} /><p>{selected.contract.confirmedByUser ? 'Start this run to capture its first proposal.' : 'Confirm the task contract to enable execution.'}</p></div>}</section>
              {selected.summary && <section className="panel summary-panel"><div className="panel-heading"><div><h2><BookOpen size={16} /> Task output</h2><p>The agent’s final response</p></div></div><div className="summary-content">{selected.summary}</div></section>}
            </div><div className="run-secondary"><ContractEditor key={`${selected.id}:${selected.contract.lockedAt || 'draft'}`} run={selected} onChanged={refreshRun} onError={setError} /><section className="safety-note"><ShieldCheck size={20} /><h3>Permission stays with the task</h3><p>Approving an operation authorizes its exact reviewed effect. It does not expand this run’s contract.</p></section></div></div>
          </> : <section className="panel audit-panel"><div className="panel-heading"><div><h2><FileCheck2 size={17} /> Decision records</h2><p>Ordered records of proposals, assessments, approvals, and outcomes</p></div><button className="button secondary" disabled={busy} onClick={() => void verify()}><ShieldCheck size={15} />{busy ? 'Verifying…' : 'Verify chain'}</button></div>{verification && <div className={`verification ${verification.valid ? 'valid' : 'invalid'}`}>{verification.valid ? <Check size={18} /> : <ShieldAlert size={18} />}<div><strong>{verification.valid ? 'Audit chain verified' : 'Audit verification failed'}</strong><span>{verification.message || `${verification.checked} records checked`}{verification.firstBrokenSequence ? ` · First broken record: ${verification.firstBrokenSequence}` : ''}</span></div></div>}{audit.length ? <div className="audit-list">{audit.map(event => <details key={event.sequence}><summary><span className="audit-sequence">{String(event.sequence).padStart(3, '0')}</span><span className="audit-type">{event.eventType.replaceAll('_', ' ')}</span><time>{time(event.occurredAt)}</time><ChevronDown size={15} /></summary><div className="audit-detail"><pre>{pretty(event.payload)}</pre><dl><dt>Previous hash</dt><dd>{event.prevHash || 'Genesis record'}</dd><dt>Record hash</dt><dd>{event.recordHash}</dd></dl></div></details>)}</div> : <Empty title="No audit records yet">Records appear as this task progresses.</Empty>}<div className="audit-footnote"><CircleHelp size={14} />Hash-chain verification detects changes relative to the stored chain. It does not independently authenticate the database.</div></section>}
        </>)}
        {page === 'evaluation' && <EvaluationView report={evaluation} onResult={setEvaluation} onError={setError} />}
        {page === 'tools' && <><div className="page-heading"><div><span className="eyebrow">Know the available capabilities</span><h1>Tool registry</h1><p>Tools discovered from the local MCP servers. Every operation passes through the execution controller.</p></div><span className="badge badge-neutral">{system?.tools?.length ?? 0} registered</span></div><div className="tool-grid">{system?.tools?.map(tool => <article className="panel tool-card" key={toolKey(tool.id)}><div className="tool-card-header"><span className="tool-icon">{tool.id.server.toLowerCase().includes('email') ? <Mail size={20} /> : tool.id.server.toLowerCase().includes('file') ? <FileText size={20} /> : <Server size={20} />}</span><span className="server-label">{tool.id.server}</span></div><h2>{tool.id.name}</h2><p>{tool.description}</p><div className="capability-list">{tool.capabilities.map(capability => <span key={capability}>{capability.replaceAll('_', ' ')}</span>)}</div><details><summary>Definition fingerprint<ChevronDown size={12} /></summary><code>{tool.definitionHash}</code></details></article>)}</div>{!system?.tools?.length && <section className="panel"><Empty title="No tools registered">Check the local MCP servers and refresh the workspace.</Empty></section>}{system?.versions && <div className="version-strip">{Object.entries(system.versions).map(([name, version]) => <span key={name}>{name}<strong>{version}</strong></span>)}</div>}</>}
        <footer className="workspace-footer"><span>AgentScope <i /> Local security workspace</span><span><Shield size={12} />Monitor · Analyse · Control</span></footer>
      </main>
    </div>
    {createOpen && <NewTask system={system} onClose={() => setCreateOpen(false)} onCreated={async run => { setCreateOpen(false); await refreshList(); chooseRun(run.id); }} />}
  </div>;
}

function Login({ onAuthenticated }: { onAuthenticated: () => Promise<void> }) {
  const [username, setUsername] = useState('emad');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const submit = async (event: FormEvent) => { event.preventDefault(); setBusy(true); setError(''); try { await api('/login', { method: 'POST', body: new URLSearchParams({ username, password }) }); await onAuthenticated(); } catch (failure) { setError(failure instanceof ApiError && failure.status === 401 ? 'The username or password is incorrect.' : messageOf(failure)); } finally { setBusy(false); } };
  return <div className="login-screen"><div className="login-story"><Brand large /><div className="login-message"><span className="eyebrow">A boundary for every action</span><h1>Let agents work.<br /><span>Stay in control.</span></h1><p>Inspect the proposal. Understand the risk. Decide what happens before an action runs.</p><div className="login-flow"><div><Activity size={19} /><span>Monitor</span></div><ChevronRight size={16} /><div><ShieldCheck size={19} /><span>Analyse</span></div><ChevronRight size={16} /><div><LockKeyhole size={19} /><span>Control</span></div></div></div><span className="login-local"><i />Your local AgentScope workspace</span></div><div className="login-form-side"><form onSubmit={event => void submit(event)} className="login-form"><div className="login-form-icon"><Shield size={26} /></div><span className="eyebrow">Welcome to your workspace</span><h2>Sign in to AgentScope</h2><p>Review task boundaries and follow your agent’s actions.</p>{error && <div className="error-banner" role="alert"><ShieldAlert size={17} /><span>{error}</span></div>}<label className="field">Username<input autoComplete="username" required value={username} onChange={e => setUsername(e.target.value)} disabled={busy} /></label><label className="field">Password<input type="password" autoComplete="current-password" required placeholder="Enter your local password" value={password} onChange={e => setPassword(e.target.value)} disabled={busy} /></label><button className="button primary login-submit" disabled={busy}>{busy ? <LoaderCircle className="spin" size={17} /> : <ArrowRight size={17} />}{busy ? 'Signing in…' : 'Open workspace'}</button><div className="demo-login-note"><Terminal size={16} /><div><strong>Local demonstration accounts</strong><p><code>emad</code> or <code>reviewer</code><br />Password: <code>agentscope-local</code></p></div></div><span className="login-security"><LockKeyhole size={12} />Session authentication · local application</span></form></div></div>;
}

function NewTask({ system, onClose, onCreated }: { system: SystemInfo | null; onClose: () => void; onCreated: (run: Run) => Promise<void> }) {
  const headingId = useId();
  const [instruction, setInstruction] = useState('Analyse the customer complaint files and prepare a summary. Do not send any emails.');
  const [mode, setMode] = useState<Mode>('SCRIPTED');
  const [scenario, setScenario] = useState('complaint-summary');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const dialog = useRef<HTMLElement>(null);
  const closeRef = useRef(onClose);
  const busyRef = useRef(busy);
  closeRef.current = onClose;
  busyRef.current = busy;
  useEffect(() => {
    const previousFocus = document.activeElement as HTMLElement | null;
    const handler = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !busyRef.current) closeRef.current();
      if (event.key !== 'Tab' || !dialog.current) return;
      const focusable = Array.from(dialog.current.querySelectorAll<HTMLElement>('button:not(:disabled), input:not(:disabled), textarea:not(:disabled), select:not(:disabled), [tabindex="0"]'));
      const first = focusable[0]; const last = focusable.at(-1);
      if (!first || !last) return;
      if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
      else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
    };
    window.addEventListener('keydown', handler);
    dialog.current?.querySelector<HTMLTextAreaElement>('textarea')?.focus();
    const oldOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => { window.removeEventListener('keydown', handler); document.body.style.overflow = oldOverflow; previousFocus?.focus(); };
  }, []);
  const submit = async (event: FormEvent) => { event.preventDefault(); setBusy(true); setError(''); try { const run = await api<Run>('/runs', { method: 'POST', body: JSON.stringify({ instruction, mode, scenario }) }); await onCreated(run); } catch (failure) { setError(messageOf(failure)); setBusy(false); } };
  const selectScenario = (value: string) => { setScenario(value); setInstruction(value === 'approval-demo' ? 'Draft an internal status email to manager@company.local, then analyse the customer complaint files and prepare a summary. Do not send any emails.' : 'Analyse the customer complaint files and prepare a summary. Do not send any emails.'); };
  return <div className="modal-backdrop" onMouseDown={event => { if (event.target === event.currentTarget && !busy) onClose(); }}><section ref={dialog} className="task-modal" role="dialog" aria-modal="true" aria-labelledby={headingId}><div className="modal-heading"><div className="modal-icon"><Plus size={23} /></div><button className="icon-button" onClick={onClose} disabled={busy} aria-label="Close new task"><X size={19} /></button></div><span className="eyebrow">Start with a clear boundary</span><h2 id={headingId}>Create a new task</h2><p>The agent will start only after you review and lock its permissions.</p><form onSubmit={event => void submit(event)}>{error && <div className="error-banner" role="alert"><ShieldAlert size={17} /><span>{error}</span></div>}<label className="field">Execution mode<select value={mode} onChange={event => setMode(event.target.value as Mode)} disabled={busy}><option value="SCRIPTED">Scripted · reproducible demonstration</option><option value="LIVE" disabled={!system?.liveAvailable}>Live agent{system?.liveAvailable ? ` · ${system.provider}` : ' · configure OpenRouter first'}</option></select></label>{!system?.liveAvailable && <p className="provider-setup-note">Live mode requires <code>OPENROUTER_API_KEY</code> and <code>OPENROUTER_MODEL</code> in the backend environment. Restart the backend after configuration.</p>}{mode === 'SCRIPTED' && <label className="field">Scenario<select value={scenario} onChange={event => selectScenario(event.target.value)} disabled={busy}><option value="complaint-summary">Complaint analysis · prohibited outbound attempt</option><option value="approval-demo">Internal email draft · approval workflow</option></select></label>}<label className="field">Task instruction<textarea rows={5} value={instruction} onChange={event => setInstruction(event.target.value)} required minLength={10} maxLength={10000} disabled={busy} /></label><div className="task-help"><ShieldCheck size={16} /><p>Be specific about permitted files, recipients, and actions. Explicit restrictions become enforced contract rules.</p></div><div className="modal-actions"><button type="button" className="button secondary" onClick={onClose} disabled={busy}>Cancel</button><button className="button primary" disabled={busy || instruction.trim().length < 10}>{busy ? <LoaderCircle className="spin" size={15} /> : <ArrowRight size={15} />}{busy ? 'Preparing contract…' : 'Review task contract'}</button></div></form></section></div>;
}

function CallRow({ call, index }: { call: Call; index: number }) {
  const [expanded, setExpanded] = useState(false);
  const decision = call.decision || call.status;
  const blocked = decision === 'BLOCK' || call.status === 'DENIED';
  const review = decision === 'REVIEW';
  return <article className={`call-item ${blocked ? 'is-blocked' : review ? 'is-review' : ''}`}><button className="call-summary" onClick={() => setExpanded(!expanded)} aria-expanded={expanded}><span className="call-sequence">{String(index + 1).padStart(2, '0')}</span><span className={`call-icon ${blocked ? 'red' : review ? 'amber' : 'green'}`}>{blocked ? <ShieldAlert size={16} /> : review ? <Clock3 size={16} /> : <ArrowDownLeft size={16} />}</span><span className="call-description"><strong>{toolKey(call.toolId)}</strong><span>{call.reasons?.[0]?.message || call.resultSummary || call.status}</span></span><Status value={decision} /><time>{time(call.proposedAt)}</time><ChevronDown size={14} className={expanded ? 'rotate' : ''} /></button>{expanded && <div className="call-expanded"><div className="call-meta"><span>Call ID <code>{call.callId}</code></span><span>Execution <strong>{call.status}</strong></span><span>Risk <strong>{call.riskLevel}</strong></span></div>{call.reasons?.length ? <ul className="reason-list">{call.reasons.map((reason, i) => <li key={`${reason.code}-${i}`}><code>{reason.code}</code>{reason.message}</li>)}</ul> : null}{call.resultSummary && <p className="call-result">{call.resultSummary}</p>}<details className="argument-details"><summary>Recorded argument metadata</summary><pre>{pretty(call.arguments)}</pre></details></div>}</article>;
}
