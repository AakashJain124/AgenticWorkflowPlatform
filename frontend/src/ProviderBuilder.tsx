import { useEffect, useMemo, useState } from 'react'
import { humanize, toIdentifier } from './processDraft'
import {
  CallDraft, PLATFORM_STATUSES, ProviderDraft, READS, ReplyCheck, SendRow, StepDraft, VALUES, checkReply, newKey, newStep, previewOf,
  providerProblems, toProviderFile,
} from './providerDraft'

const text = (draft: ProviderDraft) => `${JSON.stringify(toProviderFile(draft), null, 2)}\n`

export default function ProviderBuilder({ source, isNew, existingIds, onBack, onDirtyChange }: {
  source: ProviderDraft
  isNew: boolean
  existingIds: string[]
  onBack: () => void
  onDirtyChange: (dirty: boolean) => void
}) {
  const [draft, setDraft] = useState(source)
  const [saved, setSaved] = useState(() => text(source))
  const [view, setView] = useState<'form' | 'json'>('form')
  const [callId, setCallId] = useState('createCase')
  const [problems, setProblems] = useState<string[]>([])
  const [notice, setNotice] = useState('')
  const [reply, setReply] = useState('')
  const json = useMemo(() => text(draft), [draft])
  const dirty = json !== saved
  const call = draft.calls.find(item => item.id === callId)!
  const checks: ReplyCheck[] = reply.trim() ? checkReply(draft, call, reply) : []
  const fileName = `${draft.providerId.toLowerCase().replaceAll('_', '-')}.json`

  useEffect(() => { onDirtyChange(dirty) }, [dirty, onDirtyChange])

  const change = (patch: Partial<ProviderDraft>) => { setDraft(old => ({ ...old, ...patch })); setNotice('') }
  const changeCall = (patch: Partial<CallDraft>) => change({ calls: draft.calls.map(item => item === call ? { ...item, ...patch } : item) })
  const changeStep = (step: StepDraft, patch: Partial<StepDraft>) => changeCall({ steps: call.steps.map(item => item === step ? { ...item, ...patch } : item) })
  const changeRow = (step: StepDraft, row: SendRow, patch: Partial<SendRow>) => changeStep(step, { send: step.send.map(item => item === row ? { ...item, ...patch } : item) })
  const changeStatus = (key: number, patch: { from?: string; to?: string }) => change({ statuses: draft.statuses.map(row => row.key === key ? { ...row, ...patch } : row) })
  const download = () => {
    const found = providerProblems(draft, existingIds, isNew)
    setProblems(found)
    if (found.length) return
    const url = URL.createObjectURL(new Blob([json], { type: 'application/json' }))
    const link = Object.assign(document.createElement('a'), { href: url, download: fileName })
    link.click()
    URL.revokeObjectURL(url)
    setSaved(json); setNotice(`Downloaded ${fileName}. Put it in config/providers to keep the change and share it through Git.`)
  }

  return <div className="ap-page">
    <button className="ap-link ap-start" onClick={onBack}>← Provider types</button>
    <header className="ap-head"><div><h1>{draft.name || 'New provider type'}</h1><p>Describe how to create, read and move a case. The settings are kept as a JSON file.</p></div>
      <div className="ap-actions"><span className="ap-state" aria-live="polite">{dirty ? 'Changes not downloaded' : ''}</span>
        <button className="ap-button ap-primary" onClick={download}>Download JSON</button></div></header>
    {problems.length > 0 && <div className="ap-alert ap-stack" role="alert">{problems.map(problem => <p key={problem}>{problem}</p>)}</div>}
    {notice && <div className="ap-alert ap-success" role="status"><p>{notice}</p></div>}
    <div className="ap-tabs" role="group" aria-label="View">
      <button aria-pressed={view === 'form'} onClick={() => setView('form')}>Form</button><button aria-pressed={view === 'json'} onClick={() => setView('json')}>JSON</button></div>
    {view === 'json' ? <section className="ap-card"><div><h2>Provider type definition</h2><p>The content of config/providers/{draft.providerId ? fileName : 'your-type.json'}. It never holds a secret or a server address.</p></div>
      <pre className="ap-json">{json}</pre></section> : <>
      <section className="ap-card"><h2>Basics</h2><div className="ap-pair">
        <label className="ap-label">Name<input value={draft.name} maxLength={255} onChange={e => change({ name: e.target.value,
          ...(isNew && draft.providerId === toIdentifier(draft.name).slice(0, 40) ? { providerId: toIdentifier(e.target.value).slice(0, 40) } : {}) })} /></label>
        <label className="ap-label">Provider ID<input className="ap-mono" value={draft.providerId} disabled={!isNew} maxLength={40} onChange={e => change({ providerId: e.target.value.toUpperCase() })} /></label>
        <label className="ap-label">Description<input value={draft.description} maxLength={1000} onChange={e => change({ description: e.target.value })} /></label>
        <label className="ap-label">Test path<input className="ap-mono" value={draft.testPath} onChange={e => change({ testPath: e.target.value })} /><small>A read-only address for connection tests.</small></label>
      </div></section>
      <section className="ap-card"><div><h2>Calls</h2><p>Paths are added to the server URL of the connection. What differs between processes, such as the case type, belongs to each business process.</p></div>
        <div className="ap-calls">
          <div className="ap-ops" role="group" aria-label="Calls">{draft.calls.map((item, index) => <div key={item.id}>
            {(index === 0 || (item.action && !draft.calls[index - 1].action)) && <small>{item.action ? 'Actions' : 'Cases'}</small>}
            <button aria-pressed={item === call} onClick={() => setCallId(item.id)}>{item.title}<span>{item.steps.length === 1 ? '1 step' : `${item.steps.length} steps`}</span></button></div>)}</div>
          <div className="ap-column">
            <h3>{call.title}</h3>
            {call.action && <div className="ap-rule"><span><b>Offered when status is:</b> {call.action.from.map(humanize).join(' or ')}</span>
              <label className="ap-check"><input type="checkbox" checked={call.action.reviewersOnly} onChange={e => changeCall({ action: { ...call.action!, reviewersOnly: e.target.checked } })} /> Reviewers only</label></div>}
            {call.steps.map((step, index) => <section className="ap-step" key={step.key} aria-label={`Step ${index + 1}`}>
              <div className="ap-card-head"><h4>{call.steps.length === 1 ? 'Request' : `Step ${index + 1}`}</h4>
                {call.steps.length > 1 && <button className="ap-button" aria-label={`Remove step ${index + 1}`} onClick={() => changeCall({ steps: call.steps.filter(item => item !== step) })}>Remove step</button>}</div>
              <div className="ap-request"><select className="ap-mono" aria-label={`Method, step ${index + 1}`} value={step.method} onChange={e => changeStep(step, { method: e.target.value })}>
                {['GET', 'POST', 'PUT', 'PATCH'].map(method => <option key={method}>{method}</option>)}</select>
                <input className="ap-mono" aria-label={`Path, step ${index + 1}`} value={step.path} onChange={e => changeStep(step, { path: e.target.value })} /></div>
              {step.send.length > 0 && <div className="ap-scroll"><table className="ap-table"><thead><tr><th scope="col">Name to send</th><th scope="col">Where</th><th scope="col">Value</th><th scope="col">Remove</th></tr></thead>
                <tbody>{step.send.map(row => { const title = row.name || 'new value'; const known = VALUES.some(([id]) => id === row.value)
                  return <tr key={row.key}>
                    <td><input className="ap-mono" aria-label={`Name of ${title}`} value={row.name} onChange={e => changeRow(step, row, { name: e.target.value })} /></td>
                    <td><select aria-label={`Where ${title} goes`} value={row.where} onChange={e => changeRow(step, row, { where: e.target.value as SendRow['where'] })}><option value="body">Body</option><option value="headers">Header</option></select></td>
                    <td className="ap-value"><select aria-label={`Value of ${title}`} value={known ? row.value : ''} onChange={e => changeRow(step, row, { value: e.target.value })}>
                      {VALUES.map(([id, label]) => <option key={id} value={id}>{label}</option>)}<option value="">Fixed text</option></select>
                      {!known && <input className="ap-mono" aria-label={`Fixed text for ${title}`} value={row.value} onChange={e => changeRow(step, row, { value: e.target.value })} />}</td>
                    <td><button className="ap-icon" aria-label={`Remove ${title}`} onClick={() => changeStep(step, { send: step.send.filter(item => item !== row) })}>×</button></td></tr> })}</tbody></table></div>}
              <button className="ap-button ap-start" onClick={() => changeStep(step, { send: [...step.send, { key: newKey(), name: '', value: '{{application.id}}', where: 'body' }] })}>＋ Add value</button>
              <div><b>Take from the reply</b><p>Use a path such as /result/id, or header:ETag for a header. Leave blank what you do not need.</p></div>
              <div className="ap-pair">{READS.map(([id, label]) => <label className="ap-label" key={id}>{label}<input className="ap-mono" value={step.read[id] ?? ''}
                onChange={e => changeStep(step, { read: { ...step.read, [id]: e.target.value } })} /></label>)}</div>
            </section>)}
            <button className="ap-button ap-start" onClick={() => changeCall({ steps: [...call.steps, newStep()] })}>＋ Add step</button>
          </div>
          <aside className="ap-checks" aria-label="Request preview"><div><h2>Request preview</h2><p>With a sample loan application. Updates as you edit.</p></div><pre>{previewOf(call)}</pre></aside>
        </div></section>
      <div className="ap-halves">
        <section className="ap-card" aria-label="Statuses"><div><h2>Match statuses</h2><p>What each status in the system means on this platform.</p></div>
          {draft.statuses.map(row => { const title = row.from || 'new status'
            return <div className="ap-match" key={row.key}><input className="ap-mono" aria-label={`System status ${title}`} placeholder="System status" value={row.from} onChange={e => changeStatus(row.key, { from: e.target.value })} />
              <select aria-label={`Platform status for ${title}`} value={row.to} onChange={e => changeStatus(row.key, { to: e.target.value })}><option value="">Choose a status</option>{PLATFORM_STATUSES.map(id => <option key={id} value={id}>{humanize(id)}</option>)}</select>
              <button className="ap-icon" aria-label={`Remove status ${title}`} onClick={() => change({ statuses: draft.statuses.filter(item => item !== row) })}>×</button></div> })}
          <button className="ap-button ap-start" onClick={() => change({ statuses: [...draft.statuses, { key: newKey(), from: '', to: '' }] })}>＋ Add status</button></section>
        <section className="ap-card" aria-label="Reply check"><div><h2>Check with a sample reply</h2><p>Paste a reply from the system to see what “{call.title}” would take from it. Nothing is sent.</p></div>
          <label className="ap-label">Sample reply (JSON)<textarea className="ap-mono ap-tall" value={reply} placeholder={'{ "result": { "id": "CASE-1042", "state": "queued" } }'} onChange={e => setReply(e.target.value)} /></label>
          {checks.length > 0 && <ul className="ap-log" role="status">{checks.map(check => <li key={check.name}><b className={check.ok ? 'good' : 'bad'}>{check.ok ? 'OK' : 'Failed'}</b><span>{check.name}</span><span className="ap-detail">{check.detail}</span></li>)}</ul>}</section>
      </div></>}
  </div>
}
