import { ChangeEvent, useEffect, useRef, useState } from 'react'
import ProviderBuilder from './ProviderBuilder'
import { ConnectionRecord, ProviderRecord } from './connectionDraft'
import { ProviderDraft, ProviderFile, emptyProvider, parseProviderFile, toProviderDraft } from './providerDraft'

/** Every JSON file in config/providers, read when the UI is built or served. */
const FILES = Object.values(import.meta.glob<ProviderFile>('../../config/providers/*.json', { eager: true, import: 'default' }))

export default function ProviderTypes({ providers, connections, onDirtyChange, leave }: {
  providers: ProviderRecord[]
  connections: ConnectionRecord[]
  onDirtyChange: (dirty: boolean) => void
  leave: (go: () => void) => void
}) {
  const [open, setOpen] = useState<{ draft: ProviderDraft; isNew: boolean } | null>(null)
  const [error, setError] = useState('')
  const picker = useRef<HTMLInputElement>(null)
  const ids = [...FILES, ...providers.map(item => ({ providerId: item.id }))].map(item => item.providerId)

  useEffect(() => () => onDirtyChange(false), [onDirtyChange])

  const importFile = async (event: ChangeEvent<HTMLInputElement>) => {
    const input = event.target, file = input.files?.[0]
    setError('')
    try { if (file) setOpen({ draft: toProviderDraft(parseProviderFile(await file.text())), isNew: false }) }
    catch (e) { setError((e as Error).message) }
    finally { input.value = '' }
  }

  if (open) return <ProviderBuilder source={open.draft} isNew={open.isNew} existingIds={ids} onDirtyChange={onDirtyChange} onBack={() => leave(() => setOpen(null))} />

  return <div className="ap-page">
    <header className="ap-head"><div><h1>Provider types</h1><p>The kinds of workflow system this platform can talk to. Each connection uses one of them.</p></div>
      <div className="ap-actions"><input ref={picker} type="file" accept=".json,application/json" aria-label="Provider type file" hidden onChange={importFile} />
        <button className="ap-button" onClick={() => picker.current?.click()}>Import JSON</button>
        <button className="ap-button ap-primary" onClick={() => setOpen({ draft: emptyProvider(), isNew: true })}>＋ Add provider type</button></div></header>
    {error && <div className="ap-alert" role="alert"><p>{error}</p></div>}
    <p className="ap-warning">Types defined as JSON are a design for review. The platform does not run them yet, so they are not offered when you add a connection.</p>
    <section className="ap-card ap-flush" aria-label="Provider types"><div className="ap-scroll"><table className="ap-table ap-connections">
      <thead><tr><th scope="col">Provider type</th><th scope="col">Defined by</th><th scope="col">Connections</th><th scope="col">Status</th><th scope="col">Action</th></tr></thead>
      <tbody>{FILES.map(file => <tr key={file.providerId}>
        <td><b>{file.name}</b><code>{file.providerId}</code><small>{file.configuration.description}</small></td><td><span className="ap-badge pega">JSON file</span></td><td>Not available yet</td>
        <td><span className="ap-status">Design only</span></td>
        <td><button className="ap-button" aria-label={`Edit ${file.name}`} onClick={() => setOpen({ draft: toProviderDraft(file), isNew: false })}>Edit</button></td></tr>)}
        {providers.map(item => <tr key={item.id}>
          <td><b>{item.name}</b><code>{item.id}</code><small>{item.description}</small></td><td><span className="ap-badge camunda">Java code</span></td>
          <td>{item.needsConnection ? connections.filter(connection => connection.providerType === item.id).length : 'Not needed'}</td>
          <td><span className={`ap-status${item.ready ? ' good' : ''}`}>{item.ready ? 'Ready' : 'Connector not built yet'}</span></td><td>Edited in code</td></tr>)}</tbody></table></div></section>
    <section className="ap-card"><div className="ap-pair">
      <div><h2>JSON file</h2><p>You describe the calls on screen. One shared connector would run them, so a new system needs no Java of its own.</p></div>
      <div><h2>Java code</h2><p>A developer writes the connector. Best kept for systems whose steps are too complex to describe here.</p></div></div></section>
  </div>
}
