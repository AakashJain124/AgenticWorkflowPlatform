import { FormEvent, useEffect, useState } from 'react'
import { api } from './api'

type ProcessRecord = {
  processId: string
  name: string
  description: string
  workflowProvider: string
  requiredFields?: Array<{ name: string; label?: string; type: string }>
  optionalFields?: Array<{ name: string; label?: string; type: string }>
  requiredDocuments?: string[]
  capabilities?: string[]
  enabledTools?: string[]
  humanReviewRequired?: boolean
  [key: string]: unknown
}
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
const splitValues = (value: string) => value.split(',').map(item => item.trim()).filter(Boolean)
const parseJson = (value: string, label: string) => {
  try { return JSON.parse(value) as unknown }
  catch { throw new Error(`${label} must be valid JSON.`) }
}

export default function AdminPortal({ onBack }: { onBack: () => void }) {
  const [tab, setTab] = useState<'processes' | 'tools'>('processes')
  const [processes, setProcesses] = useState<ProcessRecord[]>([])
  const [tools, setTools] = useState<ToolRecord[]>([])
  const [allowedHosts, setAllowedHosts] = useState<string[]>([])
  const [selectedProcess, setSelectedProcess] = useState('')
  const [selectedTool, setSelectedTool] = useState('')
  const [processId, setProcessId] = useState('')
  const [processName, setProcessName] = useState('')
  const [processDescription, setProcessDescription] = useState('')
  const [workflowProvider, setWorkflowProvider] = useState('MOCK')
  const [requiredFields, setRequiredFields] = useState('[]')
  const [optionalFields, setOptionalFields] = useState('[]')
  const [requiredDocuments, setRequiredDocuments] = useState('')
  const [capabilities, setCapabilities] = useState('')
  const [enabledTools, setEnabledTools] = useState('')
  const [humanReviewRequired, setHumanReviewRequired] = useState(false)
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
    const [processItems, toolItems, hosts] = await Promise.all([
      api<ProcessRecord[]>('/admin/processes'),
      api<ToolRecord[]>('/admin/tools'),
      api<string[]>('/admin/tool-hosts'),
    ])
    setProcesses(processItems)
    setTools(toolItems)
    setAllowedHosts(hosts)
  }

  useEffect(() => { refresh().catch(e => setError(e.message)) }, [])

  const clearProcess = () => {
    setSelectedProcess('')
    setProcessId('')
    setProcessName('')
    setProcessDescription('')
    setWorkflowProvider('MOCK')
    setRequiredFields('[]')
    setOptionalFields('[]')
    setRequiredDocuments('')
    setCapabilities('')
    setEnabledTools('')
    setHumanReviewRequired(false)
  }
  const editProcess = (process: ProcessRecord) => {
    setSelectedProcess(process.processId)
    setProcessId(process.processId)
    setProcessName(process.name)
    setProcessDescription(process.description)
    setWorkflowProvider(process.workflowProvider)
    setRequiredFields(pretty(process.requiredFields))
    setOptionalFields(pretty(process.optionalFields))
    setRequiredDocuments((process.requiredDocuments ?? []).join(', '))
    setCapabilities((process.capabilities ?? []).join(', '))
    setEnabledTools((process.enabledTools ?? []).join(', '))
    setHumanReviewRequired(process.humanReviewRequired ?? false)
  }
  const saveProcess = async (event: FormEvent) => {
    event.preventDefault()
    setError(''); setNotice(''); setBusy(true)
    try {
      const definition = {
        requiredFields: parseJson(requiredFields, 'Required fields'),
        optionalFields: parseJson(optionalFields, 'Optional fields'),
        requiredDocuments: splitValues(requiredDocuments),
        capabilities: splitValues(capabilities),
        enabledTools: splitValues(enabledTools),
        humanReviewRequired,
      }
      const body = JSON.stringify({ processId, name: processName, description: processDescription, workflowProvider, definition })
      await api(`/admin/processes${selectedProcess ? `/${selectedProcess}` : ''}`, {
        method: selectedProcess ? 'PUT' : 'POST', body,
      })
      await refresh()
      setSelectedProcess(processId)
      setNotice('Process saved.')
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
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

  return <div className="admin-shell">
    <header className="admin-header">
      <div><span className="eyebrow">AWP CONFIGURATION</span><h1>Admin portal</h1></div>
      <button className="secondary" onClick={onBack}>← Back to workspace</button>
    </header>
    {error && <div className="alert error" role="alert">{error}<button onClick={() => setError('')}>×</button></div>}
    {notice && <div className="alert success">{notice}<button onClick={() => setNotice('')}>×</button></div>}
    <nav className="admin-tabs" aria-label="Admin sections">
      <button className={tab === 'processes' ? 'active' : ''} onClick={() => setTab('processes')}>Processes & capabilities</button>
      <button className={tab === 'tools' ? 'active' : ''} onClick={() => setTab('tools')}>Tools</button>
    </nav>
    {tab === 'processes' ? <div className="admin-layout">
      <section className="admin-card">
        <div className="admin-card-heading"><div><h2>Process registry</h2><p>Configure required fields, capabilities and enabled tools.</p></div>
          <button className="primary" onClick={clearProcess}>＋ New process</button></div>
        <div className="admin-record-list">
          {processes.map(item => <button key={item.processId} className={selectedProcess === item.processId ? 'selected' : ''}
            onClick={() => editProcess(item)}><b>{item.name}</b><small>{item.processId}</small></button>)}
        </div>
      </section>
      <form className="admin-card admin-form" onSubmit={saveProcess}>
        <h2>{selectedProcess ? 'Edit process' : 'Create process'}</h2>
        <label>Process ID<input required pattern="[A-Z][A-Z0-9_]{1,119}" value={processId} disabled={!!selectedProcess}
          onChange={e => setProcessId(e.target.value)} placeholder="CORPORATE_ONBOARDING" /></label>
        <label>Name<input required value={processName} onChange={e => setProcessName(e.target.value)} /></label>
        <label>Description<textarea required value={processDescription} onChange={e => setProcessDescription(e.target.value)} /></label>
        <label>Workflow provider<input required value={workflowProvider} onChange={e => setWorkflowProvider(e.target.value)} /></label>
        <div className="admin-two-col">
          <label>Required fields (JSON)<textarea className="json-input" value={requiredFields} onChange={e => setRequiredFields(e.target.value)} /></label>
          <label>Optional fields (JSON)<textarea className="json-input" value={optionalFields} onChange={e => setOptionalFields(e.target.value)} /></label>
        </div>
        <label>Required documents (comma-separated)<input value={requiredDocuments} onChange={e => setRequiredDocuments(e.target.value)} /></label>
        <label>Capabilities (comma-separated)<input value={capabilities} onChange={e => setCapabilities(e.target.value)} /></label>
        <label>Enabled tool IDs (comma-separated)<input value={enabledTools} onChange={e => setEnabledTools(e.target.value)} /></label>
        <label className="admin-checkbox"><input type="checkbox" checked={humanReviewRequired}
          onChange={e => setHumanReviewRequired(e.target.checked)} /> Human review is required</label>
        <button className="primary" disabled={busy}>{busy ? 'Saving…' : 'Save process'}</button>
      </form>
    </div> : <div className="admin-layout">
      <section className="admin-card">
        <div className="admin-card-heading"><div><h2>Tool registry</h2><p>Registered tools available to process capabilities.</p></div>
          <button className="primary" onClick={clearTool}>＋ New tool</button></div>
        <div className="admin-record-list">
          {tools.map(item => <button key={item.toolId} className={selectedTool === item.toolId ? 'selected' : ''}
            onClick={() => editTool(item)}><b>{item.name}</b><small>{item.toolId} · {item.providerType}</small></button>)}
        </div>
        <div className="allowlist-info"><b>REST host allowlist</b>
          <p>{allowedHosts.length ? allowedHosts.join(', ') : 'No REST hosts are currently allowed.'}</p>
          <small>Controlled by the server environment variable AWP_TOOL_REST_ALLOWED_HOSTS. This portal cannot add hosts.</small>
        </div>
      </section>
      <form className="admin-card admin-form" onSubmit={saveTool}>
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
        <div className="admin-two-col">
          <label>Input schema (JSON)<textarea className="json-input" value={inputSchema} onChange={e => setInputSchema(e.target.value)} /></label>
          <label>Output schema (JSON)<textarea className="json-input" value={outputSchema} onChange={e => setOutputSchema(e.target.value)} /></label>
        </div>
        <label>Timeout (100–30000 ms)<input type="number" min="100" max="30000" value={timeoutMillis}
          onChange={e => setTimeoutMillis(e.target.value)} /></label>
        <label className="admin-checkbox"><input type="checkbox" checked={confirmationRequired}
          onChange={e => setConfirmationRequired(e.target.checked)} /> Require explicit human confirmation</label>
        <button className="primary" disabled={busy}>{busy ? 'Saving…' : 'Save tool'}</button>
      </form>
    </div>}
  </div>
}
