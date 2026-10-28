import { useState } from 'react';
import { Check, LockKeyhole, ShieldCheck } from 'lucide-react';
import { api, messageOf } from '../api';
import type { Contract, Run } from '../api';

const lines = (value: string) => value.split('\n').map(s => s.trim()).filter(Boolean);
export default function ContractEditor({ run, onChanged, onError }: { run: Run; onChanged: () => Promise<void>; onError: (message: string) => void }) {
  const [draft, setDraft] = useState<Contract>(run.contract);
  const [busy, setBusy] = useState(false);
  const [saved, setSaved] = useState(false);
  const locked = Boolean(run.contract.confirmedByUser || run.contract.lockedAt);
  const update = (key: keyof Contract, value: unknown) => { setDraft({ ...draft, [key]: value }); setSaved(false); };
  const save = async (confirm: boolean) => {
    setBusy(true);
    try {
      await api(`/runs/${run.id}/contract`, { method: 'PUT', body: JSON.stringify(draft) });
      if (confirm) await api(`/runs/${run.id}/confirm`, { method: 'POST' });
      await onChanged(); setSaved(true);
    } catch (error) { onError(messageOf(error)); }
    finally { setBusy(false); }
  };
  return <section className="panel contract-panel">
    <div className="panel-heading"><div><h2><ShieldCheck size={17} /> Task contract</h2><p>{locked ? 'Confirmed boundaries for this run' : 'Review the permissions before the agent starts'}</p></div>{locked ? <span className="badge badge-locked"><LockKeyhole size={11} /> Locked</span> : <span className="badge badge-review">Needs confirmation</span>}</div>
    <div className="contract-body">
      <p className="contract-intro">{locked ? 'These boundaries apply to every proposed operation. A new scope requires a new task.' : 'Confirm only the actions, resources, and destinations this task needs. Approval cannot override a prohibited action.'}</p>
      <label className="field">Allowed actions<span className="field-hint">One qualified tool per line</span><textarea rows={3} value={(locked ? run.contract : draft).allowedActions.join('\n')} disabled={locked || busy} onChange={e => update('allowedActions', lines(e.target.value))} spellCheck={false} /></label>
      <label className="field">Permitted resources<span className="field-hint">Resource IDs or allowed paths</span><textarea rows={2} value={(locked ? run.contract : draft).allowedResources.join('\n')} disabled={locked || busy} onChange={e => update('allowedResources', lines(e.target.value))} spellCheck={false} /></label>
      <label className="field">Allowed destinations<textarea rows={2} value={(locked ? run.contract : draft).allowedDestinations.join('\n')} disabled={locked || busy} onChange={e => update('allowedDestinations', lines(e.target.value))} placeholder="No outbound destinations" spellCheck={false} /></label>
      <label className="field">Prohibited actions<textarea rows={2} value={(locked ? run.contract : draft).prohibitedActions.join('\n')} disabled={locked || busy} onChange={e => update('prohibitedActions', lines(e.target.value))} spellCheck={false} /></label>
      <label className="checkbox-row"><input type="checkbox" checked={(locked ? run.contract : draft).allowSensitiveOutbound} disabled={locked || busy} onChange={e => update('allowSensitiveOutbound', e.target.checked)} /><span>Permit sensitive data in outbound content</span></label>
      {!locked && <div className="contract-actions"><button className="button secondary" onClick={() => void save(false)} disabled={busy}>{saved ? <><Check size={14} /> Saved</> : 'Save changes'}</button><button className="button primary" onClick={() => void save(true)} disabled={busy}><LockKeyhole size={14} />{busy ? 'Saving…' : 'Confirm & lock'}</button></div>}
    </div>
  </section>;
}
