import { FormEvent, useEffect, useState } from 'react'
import { api } from './api'
import {
  AUTH_TYPES, AuthType, ConnectionDraft, ConnectionRecord, ENVIRONMENTS, ProviderRecord, changeConnectionId, connectionProblems,
  emptyConnection, hostOf, isPlainHttp, renameConnection, settingsFor, toConnectionDraft, toConnectionPayload,
} from './connectionDraft'

const STEPS = ['Choose system', 'Server and sign-in', 'Review and save']

export default function ConnectionSetup({ connection, providers, existingIds, allowedHosts, onSaved, onCancel, onDirtyChange }: {
  connection: ConnectionRecord | null
  providers: ProviderRecord[]
  existingIds: string[]
  allowedHosts: string[]
  onSaved: (connectionId: string, runTest: boolean) => Promise<void>
  onCancel: () => void
  onDirtyChange: (dirty: boolean) => void
}) {
  const isNew = !connection
  const [initial] = useState(() => connection ? toConnectionDraft(connection) : emptyConnection())
  const [draft, setDraft] = useState(initial)
  const [step, setStep] = useState(isNew ? 0 : 1)
  const [errors, setErrors] = useState<string[]>([])
  const [busy, setBusy] = useState(false)
  const dirty = JSON.stringify(draft) !== JSON.stringify(initial)
  const systems = providers.filter(item => item.needsConnection)
  const system = systems.find(item => item.id === draft.providerType)
  const payload = toConnectionPayload(draft)
  const urls = [payload.baseUrl, payload.authSettings.tokenUrl ?? '']
  const hosts = [...new Set(urls.map(hostOf).filter(Boolean))]
  const usesSecret = draft.authType !== 'NONE'

  useEffect(() => { onDirtyChange(dirty) }, [dirty, onDirtyChange])

  const change = (patch: Partial<ConnectionDraft>) => setDraft(old => ({ ...old, ...patch }))
  const setting = (key: string, value: string) => change({ authSettings: { ...draft.authSettings, [key]: value } })
  const choose = (item: ProviderRecord) => change({
    providerType: item.id,
    // Keep a path someone typed, but replace the other system's default.
    ...(!draft.testPath || systems.some(other => other.testPath === draft.testPath) ? { testPath: item.testPath } : {}),
  })
  const go = (next: number) => { setErrors([]); setStep(next) }
  const forward = (event: FormEvent) => {
    event.preventDefault()
    if (step === 2) { save(true); return }
    const problems = step === 0 ? system ? [] : ['Choose a system.'] : connectionProblems(draft, existingIds, isNew)
    setErrors(problems)
    if (!problems.length) setStep(step + 1)
  }
  const save = async (runTest: boolean) => {
    setBusy(true); setErrors([])
    try {
      await api(`/admin/connections${isNew ? '' : `/${draft.connectionId}`}`, { method: isNew ? 'POST' : 'PUT', body: JSON.stringify(payload) })
      await onSaved(draft.connectionId, runTest)
    } catch (e) { setErrors([(e as Error).message]); setBusy(false) }
  }

  return <form className="ap-page" onSubmit={forward} noValidate>
    <button type="button" className="ap-link ap-start" onClick={onCancel}>← Workflow connections</button>
    <header className="ap-head"><div><h1>{isNew ? system ? `Connect to ${system.name}` : 'Add a connection' : `Edit ${connection.name}`}</h1>
      <p>{step === 0 ? 'Choose the workflow system that will handle your applications.' : 'Enter where the server lives and how the platform should sign in.'}</p></div></header>
    <ol className="ap-steps">{STEPS.map((title, index) => <li key={title} className={index <= step ? 'on' : undefined} aria-current={index === step ? 'step' : undefined}>
      {index + 1}. {title}{index < step && <span> (done)</span>}</li>)}</ol>
    {errors.length > 0 && <div className="ap-alert ap-stack" role="alert">{errors.map(error => <p key={error}>{error}</p>)}</div>}
    <div className="ap-split">
      <section className="ap-card">
        {step === 0 && <><h2>Workflow system</h2>
          <div className="ap-pair" role="radiogroup" aria-label="Workflow system">{systems.map(item => <label key={item.id} className={`ap-choice${item === system ? ' on' : ''}`}>
            <input type="radio" name="system" checked={item === system} onChange={() => choose(item)} /><span><b>{item.name}</b><small>{item.description}</small>
              <span className={`ap-status${item.ready ? ' good' : ''}`}>{item.ready ? 'Ready' : 'Connector not built yet'}</span></span></label>)}</div>
          <p>{systems.length === 0 && 'No workflow systems that use a connection are installed. '}Need another system? A developer has to add its connector to the platform first. It then appears here.</p></>}
        {step === 1 && <><h2>Server</h2>
          <div className="ap-pair">
            <label className="ap-label">Connection name<input value={draft.name} maxLength={255} placeholder={`${system?.name ?? ''} Lending`}
              onChange={e => setDraft(isNew ? renameConnection(draft, e.target.value) : { ...draft, name: e.target.value })} /></label>
            <label className="ap-label">Environment<select value={draft.environment} onChange={e => change({ environment: e.target.value })}>
              {ENVIRONMENTS.map(([id, text]) => <option key={id} value={id}>{text}</option>)}</select></label>
          </div>
          <label className="ap-label">Connection ID<input className="ap-mono" value={draft.connectionId} disabled={!isNew} maxLength={120}
            onChange={e => setDraft(changeConnectionId(draft, e.target.value.toUpperCase()))} /></label>
          <label className="ap-label">Server URL<input type="url" value={draft.baseUrl} maxLength={1000} placeholder={system?.exampleUrl} onChange={e => change({ baseUrl: e.target.value })} /></label>
          <label className="ap-label">Test path<input className="ap-mono" value={draft.testPath} maxLength={500} aria-describedby="test-path-help" onChange={e => change({ testPath: e.target.value })} />
            <small id="test-path-help">A read-only address the test can open. Change it if your version of {system?.name} differs.</small></label>
          <hr /><h2>Sign-in</h2>
          <label className="ap-label">Method<select value={draft.authType} onChange={e => change({ authType: e.target.value as AuthType })}>
            {AUTH_TYPES.map(([id, text]) => <option key={id} value={id}>{text}</option>)}</select></label>
          <div className="ap-pair">{settingsFor(draft.authType).map(({ key, label, optional }) => <label key={key} className={`ap-label${/Url|Variable/.test(key) ? ' ap-wide' : ''}`}>{label}{optional && ' (optional)'}
            <input className={key === 'secretVariable' ? 'ap-mono' : undefined} value={draft.authSettings[key] ?? ''} maxLength={1000} autoComplete="off"
              aria-describedby={key === 'secretVariable' ? 'secret-help' : undefined} onChange={e => setting(key, e.target.value)} />
            {key === 'secretVariable' && <small id="secret-help">Enter the name of an environment variable, not the secret itself. The secret is set on the backend server and never stored here.</small>}</label>)}</div></>}
        {step === 2 && <><h2>Review</h2><dl className="ap-facts">
          {[['Connection', payload.name], ['Connection ID', payload.connectionId], ['System', system?.name], ['Environment', ENVIRONMENTS.find(([id]) => id === payload.environment)?.[1]],
            ['Server URL', payload.baseUrl], ['Test path', payload.testPath], ['Sign-in', AUTH_TYPES.find(([id]) => id === payload.authType)?.[1]],
            ...settingsFor(payload.authType).filter(({ key }) => payload.authSettings[key]).map(({ key, label }) => [label, payload.authSettings[key]])]
            .map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl></>}
        <div className="ap-actions ap-between"><button type="button" className="ap-button" disabled={busy} onClick={step === 0 || (!isNew && step === 1) ? onCancel : () => go(step - 1)}>
          {step === 0 || (!isNew && step === 1) ? 'Cancel' : 'Back'}</button>
          <span className="ap-actions">{step === 2 && <button type="button" className="ap-button" disabled={busy} onClick={() => save(false)}>Save only</button>}
            <button className="ap-button ap-primary" disabled={busy}>{busy ? 'Saving…' : step === 2 ? 'Save and test' : 'Continue →'}</button></span></div>
      </section>
      <aside className="ap-checks" aria-label="Connection test">
        <div><h2>Connection test</h2><p>What the test will check</p></div>
        <ol>
          <li><b>Host is approved</b><small>{hosts.length === 0 ? 'Enter a server URL to check it.' : hosts.map(host =>
            <span key={host}>{host}: {allowedHosts.includes(host) ? 'approved' : 'not approved yet'}</span>)}</small></li>
          {usesSecret && <li><b>Secret is set on the server</b><small className="ap-mono">{payload.authSettings.secretVariable}</small></li>}
          {draft.authType === 'OAUTH2_CLIENT_CREDENTIALS' && <li><b>Access token</b><small>The token URL accepts the client ID and secret.</small></li>}
          <li><b>Server responded</b><small>The test path answers{usesSecret && ' and accepts the sign-in'}.</small></li>
        </ol>
        {hosts.some(host => !allowedHosts.includes(host)) && <p>Add the host to AWP_TOOL_REST_ALLOWED_HOSTS on the backend server, then restart it. You can still save.</p>}
        {usesSecret && urls.some(isPlainHttp) && <p><b>This address uses http.</b> The secret would travel unencrypted. Use https if you can.</p>}
        <p>The test only reads. It does not create a case.</p>
      </aside>
    </div>
  </form>
}
