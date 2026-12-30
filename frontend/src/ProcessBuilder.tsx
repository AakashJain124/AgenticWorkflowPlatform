import { FormEvent, useEffect, useMemo, useState } from 'react'
import { api } from './api'
import { ProviderRecord } from './connectionDraft'
import {
  FieldDraft, ProcessDraft, ProcessRecord, emptyDraft, fieldNameFrom, humanize, problemsIn, toDraft, toIdentifier, toPayload,
} from './processDraft'

export type ConnectionOption = { connectionId: string; name: string; providerType: string }
export type ToolOption = { toolId: string; name: string; description: string }

const TYPES = [['string', 'Text'], ['number', 'Number'], ['boolean', 'Yes or no']]
const asJson = (draft: ProcessDraft) => JSON.stringify(toPayload(draft))
let nextKey = 0

function TagEditor({ label, items, onChange, show }: {
  label: string; items: string[]; onChange: (items: string[]) => void; show: (id: string) => string
}) {
  const [text, setText] = useState('')
  const add = () => {
    const id = toIdentifier(text)
    if (!id) return
    if (!items.includes(id)) onChange([...items, id])
    setText('')
  }
  return <div className="ap-tags">
    {items.map(item => <span className="ap-tag" key={item} title={item}>{show(item)}
      <button type="button" className="ap-icon" aria-label={`Remove ${show(item)}`}
        onClick={() => onChange(items.filter(other => other !== item))}>×</button></span>)}
    <span className="ap-tag-add"><input aria-label={`New ${label}`} placeholder={`Add ${label}`} value={text}
      onChange={e => setText(e.target.value)}
      onKeyDown={e => { if (e.key === 'Enter') { e.preventDefault(); add() } }} />
      <button type="button" className="ap-button" onClick={add} disabled={!toIdentifier(text)}>Add</button></span>
  </div>
}

export default function ProcessBuilder({ process, existingIds, tools, connections, providers, onSaved, onDirtyChange }: {
  process: ProcessRecord | null
  existingIds: string[]
  tools: ToolOption[]
  connections: ConnectionOption[]
  providers: ProviderRecord[]
  onSaved: (processId: string) => Promise<void>
  onDirtyChange: (dirty: boolean) => void
}) {
  const isNew = !process
  const initial = useMemo(() => process ? toDraft(process) : emptyDraft(), [process])
  const [draft, setDraft] = useState(initial)
  const [view, setView] = useState<'form' | 'json'>('form')
  const [busy, setBusy] = useState(false)
  const [errors, setErrors] = useState<string[]>([])
  const [copied, setCopied] = useState(false)
  const dirty = asJson(draft) !== asJson(initial)

  useEffect(() => { setDraft(initial) }, [initial])
  useEffect(() => { onDirtyChange(dirty) }, [dirty, onDirtyChange])

  const change = (patch: Partial<ProcessDraft>) => { setDraft(old => ({ ...old, ...patch })); setCopied(false) }
  const changeField = (key: string, patch: Partial<FieldDraft>) => change({
    fields: draft.fields.map(field => {
      if (field.key !== key) return field
      const next = { ...field, ...patch }
      // Applications store values under the field name, so only new fields are renamed with their label.
      if (patch.label !== undefined && !field.source)
        next.name = fieldNameFrom(patch.label, draft.fields.filter(other => other.key !== key).map(other => other.name))
      return next
    }),
  })
  const addField = () => {
    const name = fieldNameFrom('New field', draft.fields.map(field => field.name))
    change({ fields: [...draft.fields, { key: `new-${++nextKey}`, name, label: '', type: 'string', required: true, source: null }] })
  }
  const move = (index: number, by: number) => {
    const fields = [...draft.fields]
    const [field] = fields.splice(index, 1)
    fields.splice(index + by, 0, field)
    change({ fields })
  }
  const discard = () => { setDraft(initial); setErrors([]) }
  const save = async (event: FormEvent) => {
    event.preventDefault()
    const problems = problemsIn(draft, existingIds, isNew)
    setErrors(problems)
    if (problems.length) { setView('form'); return }
    setBusy(true)
    try {
      await api(`/admin/processes${process ? `/${process.processId}` : ''}`, {
        method: process ? 'PUT' : 'POST', body: JSON.stringify(toPayload(draft)),
      })
      await onSaved(draft.processId)
    } catch (e) { setErrors([(e as Error).message]) }
    finally { setBusy(false) }
  }
  const copy = async () => {
    try { await navigator.clipboard.writeText(JSON.stringify(toPayload(draft), null, 2)); setCopied(true) }
    catch { setErrors(['Could not copy. Select the text and copy it instead.']) }
  }

  const provider = providers.find(item => item.id === draft.workflowProvider)
  const matching = connections.filter(item => item.providerType === draft.workflowProvider)
  const visibleFields = draft.fields.filter(field => field.required)

  return <form className="ap-page" onSubmit={save} noValidate>
    <header className="ap-head">
      <div><h1>{draft.name || 'New process'}</h1><p>{draft.description || 'Describe what employees are preparing.'}</p></div>
      <div className="ap-actions"><span className="ap-state" aria-live="polite">{dirty ? 'Unsaved changes' : ''}</span>
        <button type="button" className="ap-button" onClick={discard} disabled={!dirty || busy}>Discard</button>
        <button className="ap-button ap-primary" disabled={!dirty || busy}>{busy ? 'Saving…' : 'Save changes'}</button></div>
    </header>
    {errors.length > 0 && <div className="ap-alert" role="alert">{errors.map(error => <p key={error}>{error}</p>)}</div>}
    <div className="ap-split">
      <div className="ap-column">
        <div className="ap-tabs" role="group" aria-label="View">
          <button type="button" aria-pressed={view === 'form'} onClick={() => setView('form')}>Form</button>
          <button type="button" aria-pressed={view === 'json'} onClick={() => setView('json')}>JSON</button>
        </div>
        {view === 'json' ? <section className="ap-card">
          <div className="ap-card-head"><div><h2>Process definition</h2><p>The request the admin API receives when you save.</p></div>
            <button type="button" className="ap-button" onClick={copy}>{copied ? 'Copied' : 'Copy'}</button></div>
          <pre className="ap-json">{JSON.stringify(toPayload(draft), null, 2)}</pre>
        </section> : <div className="ap-form"><div className="ap-group">
          <section className="ap-card">
            <h2>Basics</h2>
            <div className="ap-pair">
              <label className="ap-label">Name<input value={draft.name} maxLength={255} onChange={e => change({
                name: e.target.value,
                ...(isNew && draft.processId === toIdentifier(draft.name) ? { processId: toIdentifier(e.target.value) } : {}),
              })} /></label>
              <label className="ap-label">Process ID<input className="ap-mono" value={draft.processId} disabled={!isNew}
                onChange={e => change({ processId: e.target.value.toUpperCase() })} /></label>
            </div>
            <label className="ap-label">Description<textarea value={draft.description} maxLength={1000}
              onChange={e => change({ description: e.target.value })} /></label>
          </section>
          <section className="ap-card">
            <div><h2>Information to collect</h2><p>Required fields are listed first after you save.</p></div>
            {draft.fields.length > 0 && <div className="ap-scroll"><table className="ap-table">
              <thead><tr><th scope="col">Field</th><th scope="col">Type</th><th scope="col">Required</th><th scope="col">Order</th><th scope="col">Remove</th></tr></thead>
              <tbody>{draft.fields.map((field, index) => {
                const title = field.label || 'new field'
                return <tr key={field.key}>
                  <td><input aria-label={`Label of ${field.name}`} placeholder="Field label" value={field.label} maxLength={120}
                    onChange={e => changeField(field.key, { label: e.target.value })} /><code>{field.name}</code></td>
                  <td><select aria-label={`Type of ${title}`} value={field.type} onChange={e => changeField(field.key, { type: e.target.value })}>
                    {TYPES.map(([id, text]) => <option key={id} value={id}>{text}</option>)}</select></td>
                  <td><input type="checkbox" aria-label={`${title} is required`} checked={field.required}
                    onChange={e => changeField(field.key, { required: e.target.checked })} /></td>
                  <td className="ap-order"><button type="button" className="ap-icon" aria-label={`Move ${title} up`} disabled={index === 0}
                    onClick={() => move(index, -1)}>↑</button><button type="button" className="ap-icon" aria-label={`Move ${title} down`}
                    disabled={index === draft.fields.length - 1} onClick={() => move(index, 1)}>↓</button></td>
                  <td><button type="button" className="ap-icon" aria-label={`Remove ${title}`}
                    onClick={() => change({ fields: draft.fields.filter(other => other.key !== field.key) })}>×</button></td>
                </tr>
              })}</tbody></table></div>}
            <button type="button" className="ap-button ap-start" onClick={addField} disabled={draft.fields.length >= 100}>＋ Add field</button>
          </section>
          </div><div className="ap-group">
          <section className="ap-card">
            <div><h2>Documents to attach</h2><p>Employees upload these as PDFs before submitting.</p></div>
            <TagEditor label="document" items={draft.requiredDocuments} show={humanize} onChange={requiredDocuments => change({ requiredDocuments })} />
          </section>
          <section className="ap-card">
            <div><h2>Where submitted applications go</h2><p>The workflow system that creates the case.</p></div>
            <label className="ap-label">Workflow provider<select value={draft.workflowProvider} onChange={e => change({
              workflowProvider: e.target.value, connectionId: e.target.value === initial.workflowProvider ? initial.connectionId : '',
            })}>
              {!provider && <option value={draft.workflowProvider}>{draft.workflowProvider} (not installed)</option>}
              {providers.map(item => <option key={item.id} value={item.id}>{item.name}{!item.ready && ' (connector not built yet)'}</option>)}</select></label>
            {provider?.needsConnection && <label className="ap-label">Connection<select value={draft.connectionId} onChange={e => change({ connectionId: e.target.value })}>
              <option value="">{matching.length ? 'Not chosen yet' : 'None saved yet. Add one under Workflow connections'}</option>
              {matching.map(item => <option key={item.connectionId} value={item.connectionId}>{item.name}</option>)}</select></label>}
            {!provider?.ready && <p className="ap-warning">Submitting will fail until this connector is built.</p>}
          </section>
          <section className="ap-card">
            <div><h2>Tools the assistant can use</h2><p>The assistant can only call tools ticked here.</p></div>
            {tools.length === 0 && <p>No tools are registered yet.</p>}
            <div className="ap-pair">{tools.map(tool => {
              const on = draft.enabledTools.includes(tool.toolId)
              return <label key={tool.toolId} className={`ap-choice${on ? ' on' : ''}`}><input type="checkbox" checked={on} onChange={() => change({
                enabledTools: on ? draft.enabledTools.filter(id => id !== tool.toolId) : [...draft.enabledTools, tool.toolId],
              })} /><span><b>{tool.name}</b><small>{tool.description}</small></span></label>
            })}</div>
          </section>
          <section className="ap-card">
            <div><h2>Advanced</h2><p>Stored with the process and shown to the assistant. The platform does not enforce these yet.</p></div>
            <TagEditor label="capability" items={draft.capabilities} show={id => id} onChange={capabilities => change({ capabilities })} />
            <label className="ap-check"><input type="checkbox" checked={draft.humanReviewRequired}
              onChange={e => change({ humanReviewRequired: e.target.checked })} /> Human review is required</label>
          </section>
        </div></div>}
      </div>
      <aside className="ap-preview" aria-label="Employee preview">
        <div><h2>What employees will see</h2><p>Updates as you edit</p></div>
        <div className="ap-preview-form"><b>{draft.name || 'New process'}</b>
          {visibleFields.map(field => <div key={field.key}><span>{field.label || 'New field'}</span><div className="ap-fake-input" /></div>)}
          {visibleFields.length === 0 && <p>No required fields yet.</p>}
          {draft.requiredDocuments.length > 0 && <div className="ap-preview-docs"><span>Documents needed</span>
            <ul>{draft.requiredDocuments.map(id => <li key={id}>{humanize(id)}</li>)}</ul></div>}
        </div>
        {visibleFields.length < draft.fields.length && <p className="ap-note">Optional fields are saved, but the employee screen does not show them yet.</p>}
        {visibleFields.some(field => field.type === 'boolean') && <p className="ap-warning">The employee screen cannot fill in “Yes or no” fields yet. A required one would block submission.</p>}
      </aside>
    </div>
  </form>
}
