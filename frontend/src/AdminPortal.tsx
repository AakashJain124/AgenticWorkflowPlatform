import { FormEvent, useEffect, useState } from 'react'
import { api } from './api'
import Connections from './Connections'
import { ConnectionRecord, ProviderRecord } from './connectionDraft'
import ProcessBuilder from './ProcessBuilder'
import ProviderTypes from './ProviderTypes'
import { ProcessRecord } from './processDraft'
import './admin.css'

type ToolRecord = {
  toolId: string
  name: string
  description: string
  providerType: string
  permission?: string
  endpoint?: string
  method?: string
  inputSchema?: Record<string, string>
  outputSchema?: Record<string, string>
  confirmationRequired?: boolean
  timeoutMillis?: number
}

const pretty = (value: unknown) => JSON.stringify(value ?? [], null, 2)
const parseJson = (value: string, label: string) => {
  try { return JSON.parse(value) as unknown }
  catch { throw new Error(`${label} must be valid JSON.`) }
}

export default function AdminPortal({ onBack }: { onBack: () => void }) {
  const [tab, setTab] = useState<'processes' | 'connections' | 'providers' | 'tools'>('processes')
  const [processes, setProcesses] = useState<ProcessRecord[]>([])
  const [connections, setConnections] = useState<ConnectionRecord[]>([])
  const [providers, setProviders] = useState<ProviderRecord[]>([])
  const [tools, setTools] = useState<ToolRecord[]>([])
  const [allowedHosts, setAllowedHosts] = useState<string[]>([])
  const [selectedProcess, setSelectedProcess] = useState('')
  const [selectedTool, setSelectedTool] = useState('')
  const [creating, setCreating] = useState(false)
  const [loading, setLoading] = useState(true)
  const [dirty, setDirty] = useState(false)
  const [toolId, setToolId] = useState('')
  const [toolName, setToolName] = useState('')
  const [toolDescription, setToolDescription] = useState('')
  const [providerType, setProviderType] = useState('REST_API')
  const [permission, setPermission] = useState('CUSTOMER_READ')
  const [endpoint, setEndpoint] = useState('')
  const [method, setMethod] = useState('GET')
  const [inputSchema, setInputSchema] = useState('{\n  "query": "string"\n}')
  const [outputSchema, setOutputSchema] = useState('{\n  "results": "array"\n}')
  const [confirmationRequired, setConfirmationRequired] = useState(false)
  const [timeoutMillis, setTimeoutMillis] = useState('3000')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)

  const refresh = async () => {
    const [processItems, toolItems, hosts, connectionItems, providerItems] = await Promise.all([
      api<ProcessRecord[]>('/admin/processes'),
      api<ToolRecord[]>('/admin/tools'),
      api<string[]>('/admin/tool-hosts'),
      api<ConnectionRecord[]>('/admin/connections'),
      api<ProviderRecord[]>('/admin/providers'),
    ])
    setProcesses(processItems)
    setTools(toolItems)
    setAllowedHosts(hosts)
    setConnections(connectionItems)
    setProviders(providerItems)
  }

  useEffect(() => { refresh().catch(e => setError(e.message)).finally(() => setLoading(false)) }, [])

  // Until one is picked, show the first process.
  const current = creating ? null : processes.find(item => item.processId === selectedProcess) ?? processes[0] ?? null
  const leave = (go: () => void) => {
    if (dirty && !window.confirm('Discard your unsaved changes?')) return
    setDirty(false); setNotice(''); go()
  }
  const openProcess = (id: string) => leave(() => { setTab('processes'); setCreating(false); setSelectedProcess(id) })
  const processSaved = async (id: string) => {
    await refresh()
    setCreating(false); setSelectedProcess(id); setNotice('Process saved.')
  }
  const clearTool = () => {
    setSelectedTool('')
    setToolId('')
    setToolName('')
    setToolDescription('')
    setProviderType('REST_API')
    setPermission('CUSTOMER_READ')
    setEndpoint('')
    setMethod('GET')
    setInputSchema('{\n  "query": "string"\n}')
    setOutputSchema('{\n  "results": "array"\n}')
    setConfirmationRequired(false)
    setTimeoutMillis('3000')
  }
  const editTool = (tool: ToolRecord) => {
    setSelectedTool(tool.toolId)
    setToolId(tool.toolId)
    setToolName(tool.name)
    setToolDescription(tool.description)
    setProviderType(tool.providerType)
    setPermission(tool.permission ?? '')
    setEndpoint(tool.endpoint ?? '')
    setMethod(tool.method ?? 'GET')
    setInputSchema(pretty(tool.inputSchema))
    setOutputSchema(pretty(tool.outputSchema))
    setConfirmationRequired(tool.confirmationRequired ?? false)
    setTimeoutMillis(String(tool.timeoutMillis ?? 3000))
  }
  const saveTool = async (event: FormEvent) => {
    event.preventDefault()
    setError(''); setNotice(''); setBusy(true)
    try {
      const configuration: Record<string, unknown> = {
        permission,
        inputSchema: parseJson(inputSchema, 'Input schema'),
        outputSchema: parseJson(outputSchema, 'Output schema'),
        confirmationRequired,
        timeoutMillis: Number(timeoutMillis),
      }
      if (providerType === 'REST_API') {
        configuration.endpoint = endpoint
        configuration.method = method
      }
      await api(`/admin/tools${selectedTool ? `/${selectedTool}` : ''}`, {
        method: selectedTool ? 'PUT' : 'POST',
        body: JSON.stringify({ toolId, name: toolName, description: toolDescription, providerType, configuration }),
      })
      await refresh()
      setSelectedTool(toolId)
      setNotice('Tool saved.')
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }

  return <div className="ap-shell">
    <aside className="ap-side">
      <div className="ap-brand"><span aria-hidden="true">A</span><div><h2>Admin portal</h2><small>Agentic Workflow Platform</small></div></div>
      <nav aria-label="Admin sections">
        <button className="ap-nav" aria-current={tab === 'processes' ? 'page' : undefined}
          onClick={() => { if (tab !== 'processes') leave(() => setTab('processes')) }}>Business processes</button>
        {tab === 'processes' && <div className="ap-subnav">
          {processes.map(item => <button key={item.processId} aria-current={current?.processId === item.processId ? 'true' : undefined}
            onClick={() => { if (current?.processId !== item.processId) openProcess(item.processId) }}>{item.name}</button>)}
          <button aria-current={creating ? 'true' : undefined} onClick={() => { if (!creating) leave(() => setCreating(true)) }}>＋ New process</button>
        </div>}
        <button className="ap-nav" aria-current={tab === 'connections' ? 'page' : undefined}
          onClick={() => { if (tab !== 'connections') leave(() => setTab('connections')) }}>Workflow connections</button>
        <button className="ap-nav" aria-current={tab === 'providers' ? 'page' : undefined}
          onClick={() => { if (tab !== 'providers') leave(() => setTab('providers')) }}>Provider types</button>
        <button className="ap-nav" aria-current={tab === 'tools' ? 'page' : undefined}
          onClick={() => { if (tab !== 'tools') leave(() => setTab('tools')) }}>Lookup tools</button>
      </nav>
      <button className="ap-nav ap-back" onClick={() => leave(onBack)}>← Back to workspace</button>
    </aside>
    <main className="ap-main">
    {error && <div className="ap-alert" role="alert"><p>{error}</p><button className="ap-icon" aria-label="Dismiss" onClick={() => setError('')}>×</button></div>}
    {notice && <div className="ap-alert ap-success" role="status"><p>{notice}</p><button className="ap-icon" aria-label="Dismiss" onClick={() => setNotice('')}>×</button></div>}
    {tab !== 'tools' ? loading ? <div className="ap-page" role="status" aria-label="Loading">
      <div className="ap-shimmer" style={{ width: '40%', height: 36 }} /><div className="ap-shimmer" style={{ height: 180 }} /><div className="ap-shimmer" style={{ height: 320 }} />
    </div> : tab === 'connections' ? <Connections connections={connections} providers={providers} processes={processes} allowedHosts={allowedHosts}
      onChanged={refresh} onDirtyChange={setDirty} leave={leave} />
    : tab === 'providers' ? <ProviderTypes providers={providers} connections={connections} onDirtyChange={setDirty} leave={leave} />
    : <ProcessBuilder key={current?.processId ?? 'new'} process={current} existingIds={processes.map(item => item.processId)}
      tools={tools} connections={connections} providers={providers} onSaved={processSaved} onDirtyChange={setDirty} />
    : <div className="ap-page"><header className="ap-head"><div><h1>Lookup tools</h1><p>Services the assistant can call while preparing an application.</p></div>
      <button className="ap-button ap-primary" onClick={clearTool}>＋ New tool</button></header>
    <div className="ap-tools">
      <section className="ap-card">
        <h2>Registered tools</h2>
        <div className="ap-records">
          {tools.map(item => <button key={item.toolId} aria-pressed={selectedTool === item.toolId}
            onClick={() => editTool(item)}><b>{item.name}</b><small className="ap-mono">{item.toolId}</small><small>{item.providerType}</small></button>)}
        </div>
        <div className="ap-hosts"><b>Approved REST hosts</b>
          <p>{allowedHosts.length ? allowedHosts.join(', ') : 'No REST hosts are currently allowed.'}</p>
          <small>Set on the server with AWP_TOOL_REST_ALLOWED_HOSTS. This portal cannot add hosts.</small>
        </div>
      </section>
      <form className="ap-card ap-tool-form" onSubmit={saveTool}>
        <h2>{selectedTool ? 'Edit tool' : 'Create tool'}</h2>
        <label>Tool ID<input required pattern="[A-Z][A-Z0-9_]{1,119}" value={toolId} disabled={!!selectedTool}
          onChange={e => setToolId(e.target.value)} placeholder="CUSTOMER_LOOKUP" /></label>
        <label>Name<input required value={toolName} onChange={e => setToolName(e.target.value)} /></label>
        <label>Description<textarea required value={toolDescription} onChange={e => setToolDescription(e.target.value)} /></label>
        <label>Provider<select value={providerType} onChange={e => setProviderType(e.target.value)}>
          <option value="REST_API">REST API</option><option value="MOCK_API">Mock API</option>
        </select></label>
        <label>Permission<input required value={permission} onChange={e => setPermission(e.target.value)} /></label>
        {providerType === 'REST_API' && <>
          <label>Endpoint<input required type="url" value={endpoint} onChange={e => setEndpoint(e.target.value)}
            placeholder="https://allowed.example.com/lookup" /></label>
          <label>HTTP method<select value={method} onChange={e => setMethod(e.target.value)}>
            <option>GET</option><option>POST</option></select></label>
        </>}
        <div className="ap-pair">
          <label>Input schema (JSON)<textarea className="ap-mono ap-tall" value={inputSchema} onChange={e => setInputSchema(e.target.value)} /></label>
          <label>Output schema (JSON)<textarea className="ap-mono ap-tall" value={outputSchema} onChange={e => setOutputSchema(e.target.value)} /></label>
        </div>
        <label>Timeout (100–30000 ms)<input type="number" min="100" max="30000" value={timeoutMillis}
          onChange={e => setTimeoutMillis(e.target.value)} /></label>
        <label className="ap-check"><input type="checkbox" checked={confirmationRequired}
          onChange={e => setConfirmationRequired(e.target.checked)} /> Require explicit human confirmation</label>
        <button className="ap-button ap-primary ap-start" disabled={busy}>{busy ? 'Saving…' : 'Save tool'}</button>
      </form>
    </div></div>}
    </main>
  </div>
}
