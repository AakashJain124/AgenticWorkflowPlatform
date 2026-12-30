import { useEffect, useState } from 'react'
import { api } from './api'
import ConnectionSetup from './ConnectionSetup'
import { AUTH_TYPES, ConnectionRecord, ENVIRONMENTS, ProviderRecord, hostOf, settingsFor, toConnectionDraft } from './connectionDraft'
import { ProcessRecord } from './processDraft'

const STATUS = {
  CONNECTED: ['✓', 'Connected', 'good'], SIGN_IN_FAILED: ['×', 'Sign-in failed', 'bad'], FAILED: ['×', 'Test failed', 'bad'],
  NONE: ['–', 'Not tested', ''], BUILT_IN: ['–', 'Built in', ''],
} as const
const environmentName = (id: string) => ENVIRONMENTS.find(([key]) => key === id)?.[1] ?? id
const when = (value: string | null) => value ? new Date(value).toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' }) : 'Never'

function Status({ of }: { of: keyof typeof STATUS }) {
  const [icon, text, tone] = STATUS[of]
  return <span className={`ap-status ${tone}`}><span aria-hidden="true">{icon}</span>{text}</span>
}

export default function Connections({ connections, providers, processes, allowedHosts, onChanged, onDirtyChange, leave }: {
  connections: ConnectionRecord[]
  providers: ProviderRecord[]
  processes: ProcessRecord[]
  allowedHosts: string[]
  onChanged: () => Promise<void>
  onDirtyChange: (dirty: boolean) => void
  leave: (go: () => void) => void
}) {
  const [selected, setSelected] = useState('')
  const [setup, setSetup] = useState<'new' | 'edit' | null>(null)
  const [view, setView] = useState<'configuration' | 'log' | 'json'>('configuration')
  const [search, setSearch] = useState('')
  const [environment, setEnvironment] = useState('')
  const [testing, setTesting] = useState('')
  const [error, setError] = useState('')

  useEffect(() => () => onDirtyChange(false), [onDirtyChange])

  const current = connections.find(item => item.connectionId === selected) ?? connections[0]
  const words = search.trim().toLowerCase()
  const shown = connections.filter(item => (!environment || item.environment === environment)
    && `${item.name} ${item.baseUrl} ${item.providerType}`.toLowerCase().includes(words))
  const system = providers.find(item => item.id === current?.providerType)
  const builtIn = providers.filter(item => !item.needsConnection && !environment && `${item.name} ${item.id} in-process`.toLowerCase().includes(words))
  const usedBy = processes.filter(item => item.connectionId === current?.connectionId)

  const test = async (id: string) => {
    setTesting(id); setSelected(id); setView('log'); setError('')
    try { await api(`/admin/connections/${id}/test`, { method: 'POST' }); await onChanged() }
    catch (e) { setError((e as Error).message) }
    finally { setTesting('') }
  }
  const saved = async (id: string, runTest: boolean) => {
    await onChanged()
    onDirtyChange(false); setSetup(null); setSelected(id); setView('configuration'); setSearch(''); setEnvironment('')
    if (runTest) await test(id)
  }

  if (setup) return <ConnectionSetup connection={setup === 'edit' ? current : null} providers={providers} allowedHosts={allowedHosts}
    existingIds={connections.map(item => item.connectionId)} onSaved={saved} onDirtyChange={onDirtyChange}
    onCancel={() => leave(() => setSetup(null))} />

  return <div className="ap-page">
    <header className="ap-head"><div><h1>Workflow connections</h1><p>The systems where submitted applications become cases.</p></div>
      <button className="ap-button ap-primary" onClick={() => setSetup('new')}>＋ Add connection</button></header>
    {error && <div className="ap-alert" role="alert"><p>{error}</p></div>}
    <section className="ap-card ap-flush" aria-label="Connections">
      <div className="ap-toolbar">
        <input type="search" aria-label="Search connections" placeholder="Search name, host or provider" value={search} onChange={e => setSearch(e.target.value)} />
        <select aria-label="Environment" value={environment} onChange={e => setEnvironment(e.target.value)}>
          <option value="">All environments</option>{ENVIRONMENTS.map(([id, text]) => <option key={id} value={id}>{text}</option>)}</select>
        <span role="status">{shown.length} of {connections.length} shown</span>
      </div>
      <div className="ap-scroll"><table className="ap-table ap-connections">
        <thead><tr><th scope="col">Connection</th><th scope="col">Provider</th><th scope="col">Environment</th><th scope="col">Last test</th><th scope="col">Status</th><th scope="col">Action</th></tr></thead>
        <tbody>{shown.map(item => <tr key={item.connectionId} className={item === current ? 'on' : undefined}>
          <td><button className="ap-link" aria-pressed={item === current} onClick={() => setSelected(item.connectionId)}>{item.name}</button><code>{hostOf(item.baseUrl)}</code></td>
          <td><span className={`ap-badge ${item.providerType.toLowerCase()}`}>{item.providerType}</span></td>
          <td>{environmentName(item.environment)}</td>
          <td>{when(item.lastTestedAt)}</td>
          <td><Status of={item.lastTest?.status ?? 'NONE'} /></td>
          <td><button className="ap-button" aria-label={`Test ${item.name}`} disabled={!!testing} onClick={() => test(item.connectionId)}>{testing === item.connectionId ? 'Testing…' : 'Test'}</button></td>
        </tr>)}
          {builtIn.map(item => <tr key={item.id}>
            <td><b>{item.name}</b><code>in-process</code></td><td><span className="ap-badge">{item.id}</span></td><td>Demo</td><td>Not needed</td><td><Status of="BUILT_IN" /></td><td /></tr>)}
        </tbody></table></div>
      {connections.length === 0 ? <p className="ap-empty">No connections yet. Add one to get started.</p>
        : shown.length === 0 && <p className="ap-empty">No connections match your search.</p>}
    </section>
    {current && <section className="ap-card" aria-label="Connection details">
      <div className="ap-card-head ap-wrap"><h2>{current.name}</h2>
        <div className="ap-tabs" role="group" aria-label="Details view">
          {([['configuration', 'Configuration'], ['log', 'Test log'], ['json', 'JSON']] as const).map(([id, text]) =>
            <button key={id} aria-pressed={view === id} onClick={() => setView(id)}>{text}</button>)}</div>
        <button className="ap-button" onClick={() => setSetup('edit')}>Edit</button></div>
      {view === 'configuration' && <><dl className="ap-facts">
        <div><dt>Connection ID</dt><dd className="ap-mono">{current.connectionId}</dd></div>
        <div><dt>Server URL</dt><dd className="ap-mono">{current.baseUrl}</dd></div>
        <div><dt>Test path</dt><dd className="ap-mono">{current.testPath}</dd></div>
        <div><dt>Sign-in</dt><dd>{AUTH_TYPES.find(([id]) => id === current.authType)?.[1]}</dd></div>
        {settingsFor(current.authType).filter(({ key }) => current.authSettings[key]).map(({ key, label }) =>
          <div key={key}><dt>{label}</dt><dd className="ap-mono">{current.authSettings[key]}</dd></div>)}
        <div><dt>Used by</dt><dd>{usedBy.length ? usedBy.map(item => item.name).join(', ') : 'No processes yet'}</dd></div>
      </dl>{!system?.ready && <p className="ap-warning">You can save and test this connection, but applications cannot be sent to {system?.name ?? current.providerType} until its connector is built.</p>}</>}
      {view === 'log' && (testing === current.connectionId ? <div role="status" aria-label="Testing connection" className="ap-column">
        {[1, 2, 3].map(line => <div key={line} className="ap-shimmer" style={{ height: 32 }} />)}</div>
        : current.lastTest ? <ul className="ap-log">{current.lastTest.steps.map(step => <li key={step.name}>
          <b className={step.status === 'OK' ? 'good' : 'bad'}>{step.status === 'OK' ? 'OK' : 'Failed'}</b><span>{step.name}</span><span className="ap-detail">{step.detail}</span></li>)}</ul>
          : <p>This connection has not been tested since it was last saved.</p>)}
      {view === 'json' && <pre className="ap-json">{JSON.stringify(toConnectionDraft(current), null, 2)}</pre>}
    </section>}
  </div>
}
