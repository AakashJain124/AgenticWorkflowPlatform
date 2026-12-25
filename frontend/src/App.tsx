import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, AgentActivityEvent, Application, Conversation, Message, ProcessDefinition, ProcessInfo, Proposal, setIdentity } from './api'
import AdminPortal from './AdminPortal'

const fieldLabel = (name: string) => name.replace(/([A-Z])/g, ' $1').replace(/^./, s => s.toUpperCase())
type WorkflowAction = { action: string; label: string; requiresReviewer: boolean }
type WorkflowEvent = { action: string; actor: string; fromStatus: string; toStatus: string; occurredAt: string }

export default function App() {
  const [identity, setIdentityState] = useState('employee')
  const [demoPassword, setDemoPassword] = useState('demo')
  const [processes, setProcesses] = useState<ProcessInfo[]>([])
  const [process, setProcess] = useState<ProcessDefinition | null>(null)
  const [conversations, setConversations] = useState<Array<{ id: string; processId: string }>>([])
  const [conversation, setConversation] = useState<Conversation | null>(null)
  const [applications, setApplications] = useState<Application[]>([])
  const [application, setApplication] = useState<Application | null>(null)
  const [availableActions, setAvailableActions] = useState<WorkflowAction[]>([])
  const [workflowHistory, setWorkflowHistory] = useState<WorkflowEvent[]>([])
  const [fields, setFields] = useState<Record<string, string>>({})
  const [draft, setDraft] = useState('')
  const [proposal, setProposal] = useState<Proposal | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [toolResult, setToolResult] = useState('')
  const [customerQuery, setCustomerQuery] = useState('')
  const [uploadType, setUploadType] = useState('')
  const [documentPreview, setDocumentPreview] = useState('')
  const [agentActivity, setAgentActivity] = useState<AgentActivityEvent[]>([])
  const [showAgentActivity, setShowAgentActivity] = useState(false)
  const [showAdminPortal, setShowAdminPortal] = useState(false)

  const refreshApps = useCallback(async () => {
    const items = await api<Application[]>('/applications')
    setApplications(items)
  }, [])

  useEffect(() => {
    setIdentity(identity, demoPassword)
    Promise.all([api<ProcessInfo[]>('/processes'), api<Array<{ id: string; processId: string }>>('/conversations'),
      api<Application[]>('/applications')])
      .then(([p, c, a]) => { setProcesses(p); setConversations(c); setApplications(a) })
      .catch(e => setError(e.message))
  }, [identity, demoPassword, refreshApps])

  useEffect(() => {
    if (!conversation) { setAgentActivity([]); return }
    let active = true
    const load = () => api<AgentActivityEvent[]>(`/conversations/${conversation.id}/activity`)
      .then(events => { if (active) setAgentActivity(events) })
      .catch(e => { if (active) setError(e.message) })
    void load()
    if (!busy) return () => { active = false }
    const timer = window.setInterval(() => { void load() }, 1000)
    return () => { active = false; window.clearInterval(timer) }
  }, [conversation?.id, busy])

  const loadProcess = async (processId: string) => {
    if (!processId) { setProcess(null); return }
    const detail = await api<ProcessDefinition>(`/processes/${processId}`)
    setProcess(detail)
    setUploadType(detail.requiredDocuments?.[0] ?? '')
  }
  const startConversation = async () => {
    if (!process) { setError('Select a process first.'); return }
    setError(''); setNotice('')
    try {
      const next = await api<Conversation>('/conversations', {
        method: 'POST', body: JSON.stringify({ processId: process.processId }),
      })
      setConversation(next); setApplications(await api<Application[]>('/applications'))
      setProposal(null); setApplication(null); setFields({}); setDraft('')
      setAvailableActions([]); setDocumentPreview('')
      setWorkflowHistory([])
      setConversations(await api('/conversations'))
    } catch (e) { setError((e as Error).message) }
  }
  const openConversation = async (id: string) => {
    try {
      const next = await api<Conversation>(`/conversations/${id}`)
      setConversation(next); setProposal(null)
      if (next.processId) await loadProcess(next.processId)
    } catch (e) { setError((e as Error).message) }
  }
  const chooseApplication = async (app: Application) => {
    try {
      const detail = await api<Application>(`/applications/${app.id}`)
      const actions = await api<WorkflowAction[]>(`/applications/${app.id}/actions`)
      const history = await api<WorkflowEvent[]>(`/applications/${app.id}/history`)
      setApplication(detail)
      setAvailableActions(actions)
      setWorkflowHistory(history)
      setDocumentPreview('')
      setFields(Object.fromEntries(Object.entries(detail.fields ?? {}).map(([k, v]) => [k, String(v ?? '')])))
      await loadProcess(detail.processId)
      setProposal(null)
    } catch (e) { setError((e as Error).message) }
  }
  const sendMessage = async () => {
    if (!conversation || !draft.trim()) return
    setBusy(true); setError('')
    const content = draft.trim(); setDraft('')
    try {
      const result = await api<{ assistantMessage: Message; processId: string; suggestedFields: Record<string, unknown> }>(
        `/conversations/${conversation.id}/messages`, {
          method: 'POST', body: JSON.stringify({ content, processId: process?.processId }),
        })
      setConversation(await api<Conversation>(`/conversations/${conversation.id}`))
      if (!process && result.processId) await loadProcess(result.processId)
      if (Object.keys(result.suggestedFields).length) {
        const next = Object.fromEntries(Object.entries(result.suggestedFields).map(([k, v]) => [k, String(v)]))
        setFields(old => ({ ...old, ...next }))
      }
    } catch (e) { setError((e as Error).message); setDraft(content) }
    finally { setBusy(false) }
  }
  const createDraft = async () => {
    if (!process) return
    setBusy(true); setError('')
    try {
      const app = await api<Application>('/applications', {
        method: 'POST', headers: { 'Idempotency-Key': `draft-${conversation?.id ?? crypto.randomUUID()}` },
        body: JSON.stringify({ processId: process.processId, fields, conversationId: conversation?.id }),
      })
      await chooseApplication(app)
      setApplications(await api<Application[]>('/applications'))
      setNotice('Draft created. Review the suggested fields and attach the required documents.')
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }
  const saveFields = async () => {
    if (!application) return
    setBusy(true); setError('')
    try {
      const saved = await api<Application>(`/applications/${application.id}`, {
        method: 'PATCH', body: JSON.stringify(fields),
      })
      await chooseApplication(saved); setNotice('Draft fields saved.')
      await refreshApps()
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }
  const upload = async (file?: File) => {
    if (!file || !application) return
    const body = new FormData()
    body.set('file', file); body.set('applicationId', application.id)
    if (conversation) body.set('conversationId', conversation.id)
    body.set('documentType', uploadType || 'OTHER')
    setBusy(true); setError('')
    try {
      const result = await api<{ textPreview: string; extractionStatus: string }>('/documents/upload', { method: 'POST', body })
      setDocumentPreview(result.textPreview)
      await chooseApplication(application)
      setNotice('Document uploaded. Extracted text is unverified and must be reviewed.')
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }
  const propose = async () => {
    if (!application) return
    setBusy(true); setError('')
    try {
      const saved = await api<Proposal>('/action-proposals', {
        method: 'POST', body: JSON.stringify({ applicationId: application.id, fields }),
      })
      setProposal(saved); setConfirming(true)
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }
  const confirmProposal = async () => {
    if (!proposal) return
    setBusy(true); setError('')
    try {
      await api(`/action-proposals/${proposal.id}/confirm`, { method: 'POST' })
      setConfirming(false); setProposal(null)
      await chooseApplication(application!)
      await refreshApps()
      setNotice('Submitted to the workflow system for human review.')
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }
  const rejectProposal = async () => {
    try {
      if (proposal) await api(`/action-proposals/${proposal.id}/reject`, { method: 'POST' })
      setProposal(null); setConfirming(false)
    } catch (e) { setError((e as Error).message) }
  }
  const searchCustomer = async () => {
    if (!customerQuery.trim()) return
    setError(''); setBusy(true)
    try {
      const result = await api<{ executionStatus: string; result: unknown }>('/tools/CUSTOMER_SEARCH/execute', {
        method: 'POST', body: JSON.stringify({ input: { query: customerQuery }, conversationId: conversation?.id }),
      })
      setToolResult(JSON.stringify(result.result, null, 2))
    } catch (e) { setError((e as Error).message) }
    finally { setBusy(false) }
  }
  const reviewAction = async (action: string) => {
    if (!application) return
    try {
      await api(`/applications/${application.id}/review-actions`, {
        method: 'POST', body: JSON.stringify({ action }),
      })
      await chooseApplication(application); await refreshApps()
    } catch (e) { setError((e as Error).message) }
  }
  const messages = useMemo(() => conversation?.messages ?? [], [conversation])
  const canReview = identity === 'reviewer' || identity === 'admin'
  const canEdit = !!application && application.createdBy === identity
  const missing = application
    ? [...(application.missingRequiredFields ?? []), ...(application.missingRequiredDocuments ?? [])] : []

  if (showAdminPortal) return <AdminPortal onBack={() => setShowAdminPortal(false)} />

  return <div className="app-shell">
    <aside className="sidebar">
      <div className="brand"><span className="brand-icon">A</span><div><b>AWP</b><small>Workflow assistant</small></div></div>
      <button className="primary full" onClick={startConversation}>＋ New conversation</button>
      <div className="side-section">
        <label>BUSINESS PROCESS</label>
        <select value={process?.processId ?? ''} onChange={e => loadProcess(e.target.value).catch(err => setError(err.message))}>
          <option value="">Choose a process</option>
          {processes.map(p => <option key={p.processId} value={p.processId}>{p.name}</option>)}
        </select>
      </div>
      <div className="side-section side-grow">
        <label>RECENT CONVERSATIONS</label>
        {conversations.map(item => <button className={`side-link ${conversation?.id === item.id ? 'selected' : ''}`}
          key={item.id} onClick={() => openConversation(item.id)}>
          <span className="chat-icon">◌</span>{item.processId?.replaceAll('_', ' ') || 'New conversation'}
        </button>)}
        {!conversations.length && <p className="muted small-text">Your conversations will appear here.</p>}
      </div>
      <div className="side-section side-grow">
        <label>APPLICATIONS</label>
        {applications.map(app => <button key={app.id} className={`side-link ${application?.id === app.id ? 'selected' : ''}`}
          onClick={() => chooseApplication(app)}>
          <span className={`status-dot ${app.status.toLowerCase()}`} />{app.fields?.companyName as string || app.fields?.applicantName as string || app.processId}
        </button>)}
      </div>
      <div className="identity">
        <span className="avatar">{identity[0].toUpperCase()}</span>
        <div><b>{identity}</b><small>Demo identity · local only</small></div>
        <input className="demo-password" aria-label="Demo password" type="password" value={demoPassword}
          onChange={e => setDemoPassword(e.target.value)} />
        <select aria-label="Demo identity" value={identity} onChange={e => setIdentityState(e.target.value)}>
          <option value="employee">Employee</option><option value="reviewer">Reviewer</option><option value="admin">Admin</option>
        </select>
      </div>
    </aside>

    <main className="main-panel">
      <header className="topbar">
        <div><span className="eyebrow">AGENTIC WORKFLOW PLATFORM</span><h1>{process?.name ?? 'Application workspace'}</h1></div>
        <div className="topbar-actions">
          <div className="connection"><span className="live-dot" /> Agent workspace</div>
          {identity === 'admin' && <button className="admin-link" onClick={() => setShowAdminPortal(true)}>Admin portal ↗</button>}
        </div>
      </header>
      {error && <div className="alert error" role="alert">{error}<button onClick={() => setError('')}>×</button></div>}
      {notice && <div className="alert success">{notice}<button onClick={() => setNotice('')}>×</button></div>}
      <section className="chat-area" aria-label="Conversation">
        {!conversation ? <div className="welcome">
          <div className="welcome-mark">✳</div><h2>What can I help you prepare?</h2>
          <p>Choose a business process and start a conversation. I can help organize information and prepare a draft for your review.</p>
          <div className="suggestion-row">
            {processes.map(p => <button key={p.processId} className="suggestion" onClick={() => {
                loadProcess(p.processId).then(() => setNotice(`${p.name} selected. Start a conversation when you're ready.`))
                  .catch(err => setError(err.message))
            }}><span>＋</span>{p.name}<b>→</b></button>)}
          </div>
        </div> : <div className="messages">
          {messages.map(message => <article key={message.id} className={`message ${message.role.toLowerCase()}`}>
            <div className="message-avatar">{message.role === 'USER' ? identity[0].toUpperCase() : '✳'}</div>
            <div><div className="message-author">{message.role === 'USER' ? identity : 'AWP assistant'} <time>{new Date(message.createdAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</time></div>
              <div className="message-content">{message.content}</div>
              {message.role === 'ASSISTANT' && <span className="unverified-label">AI suggestion · unverified</span>}
            </div>
          </article>)}
          {busy && <div className="activity"><span className="spinner" /> Preparing response…</div>}
        </div>}
      </section>
      <div className="composer-wrap">
        {application && <div className="attached-context"><span className="live-dot" /> Working on {application.fields.companyName as string || application.fields.applicantName as string || application.id.slice(0, 8)}</div>}
        <div className="composer">
          <textarea aria-label="Message" value={draft} onChange={e => setDraft(e.target.value)}
            onKeyDown={e => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); sendMessage() } }}
            placeholder={conversation ? 'Describe what you need to prepare…' : 'Start a conversation to continue…'} disabled={!conversation || busy} />
          <div className="composer-actions"><span>AI suggestions are not verified business decisions.</span>
            <button className="send-button" onClick={sendMessage} disabled={!conversation || !draft.trim() || busy} aria-label="Send message">↑</button></div>
        </div>
      </div>
    </main>

    <aside className="details-panel">
      <div className="panel-heading"><div><span className="eyebrow">CASE WORKSPACE</span>
        <h2>{showAgentActivity ? 'Agent activity' : 'Application details'}</h2></div>
        <div className="panel-controls">
          <button className={!showAgentActivity ? 'selected' : ''} onClick={() => setShowAgentActivity(false)}>Details</button>
          <button className={showAgentActivity ? 'selected' : ''} onClick={() => setShowAgentActivity(true)}>
            Activity{agentActivity.length > 0 ? ` · ${agentActivity.length}` : ''}
          </button>
          {!showAgentActivity && application && <span className={`badge ${application.status.toLowerCase()}`}>{application.status.replaceAll('_', ' ')}</span>}
        </div>
      </div>
      {showAgentActivity ? <div className="details-scroll trace-list">
        {!conversation && <p className="muted small-text">Start or select a conversation to view its agent activity.</p>}
        {conversation && !agentActivity.length && <p className="muted small-text">Agent activity will appear here when a message is processed.</p>}
        {agentActivity.map(event => <article className={`trace-event ${event.status.toLowerCase()}`} key={event.id}>
          <div className="trace-event-head"><b>{event.eventType.replaceAll('_', ' ')}</b><span>{event.status}</span></div>
          <p>{event.summary}</p>
          <div className="trace-meta">
            {event.iteration > 0 && <span>Tool call {event.iteration}</span>}
            {event.toolId && <span>{event.toolId}</span>}
            <time>{new Date(event.createdAt).toLocaleTimeString()}</time>
          </div>
          {Object.keys(event.details ?? {}).length > 0 && <details>
            <summary>{event.eventType.startsWith('TOOL_') ? 'Tool input / output' : 'Event details'}</summary>
            <pre>{JSON.stringify(event.details, null, 2)}</pre>
          </details>}
        </article>)}
        {agentActivity.some(event => event.eventType === 'MODEL_REQUEST') &&
          <p className="footnote">Operational trace only; hidden model reasoning is not recorded or displayed.</p>}
      </div> : <>
      {!application ? <div className="empty-details">
        <div className="empty-icon">▤</div><b>No application draft yet</b><p>Start a conversation, review suggestions, then create a draft to see its fields here.</p>
        {process && conversation && <button className="primary" onClick={createDraft} disabled={busy}>Create draft</button>}
      </div> : <>
        <div className="details-scroll">
          <div className="section-head"><h3>Application fields</h3><span className="state-pill">Employee review</span></div>
          {process?.requiredFields?.map(field => <label className="field" key={field.name}>
            <span>{field.label ?? fieldLabel(field.name)} <i>{application.fieldProvenance?.[field.name]?.source.replaceAll('_', ' ') ?? 'Unverified'} · unverified</i></span>
            <input value={fields[field.name] ?? ''} type={field.type === 'number' ? 'number' : 'text'}
              disabled={!canEdit}
              onChange={e => setFields(old => ({ ...old, [field.name]: e.target.value }))} />
          </label>)}
          {canEdit && ['DRAFT', 'MORE_INFORMATION_REQUIRED'].includes(application.status) &&
            <button className="secondary full" onClick={saveFields} disabled={busy}>Save draft fields</button>}
          {missing.length > 0 && <div className="missing-box"><b>Still needed ({missing.length})</b>
            {missing.map(item => <div key={item}><span>!</span>{fieldLabel(item)}</div>)}</div>}
          {missing.length === 0 && <div className="verified-box"><span>✓</span> Required fields and documents are present</div>}

          <div className="section-head document-head"><h3>Supporting documents</h3><span>{application.documents?.length ?? 0}</span></div>
          {application.documents?.map(doc => <div className="document-item" key={doc.documentId}>
            <span className="pdf-icon">PDF</span><div><b>{doc.filename}</b><small>{fieldLabel(doc.documentType)} · {doc.extractionStatus.replaceAll('_', ' ')}</small></div><span className="unverified-dot" title="Unverified">●</span>
          </div>)}
          {documentPreview && <div className="extracted-preview"><b>Extracted text · unverified</b><p>{documentPreview}</p></div>}
          {workflowHistory.length > 0 && <div className="history-section">
            <div className="section-head"><h3>Workflow history</h3></div>
            {workflowHistory.map((event, index) => <div className="history-item" key={`${event.occurredAt}-${index}`}>
              <span className="history-marker">✓</span><div><b>{fieldLabel(event.action)}</b>
                <small>{event.fromStatus.replaceAll('_', ' ')} → {event.toStatus.replaceAll('_', ' ')}</small>
                <small>{event.actor} · {new Date(event.occurredAt).toLocaleString()}</small></div>
            </div>)}
          </div>}
          <div className="upload-control">
            <select aria-label="Document type" value={uploadType} onChange={e => setUploadType(e.target.value)}>
              {(process?.requiredDocuments ?? []).map(type => <option key={type} value={type}>{fieldLabel(type)}</option>)}
              <option value="OTHER">Other</option>
            </select>
            <label className="upload-button">＋ Upload PDF<input type="file" accept="application/pdf,.pdf"
              onChange={e => upload(e.target.files?.[0])} disabled={busy || !canEdit} /></label>
          </div>
          <p className="footnote">Text extraction does not verify document authenticity or extracted facts.</p>

          <div className="section-head tools-head"><h3>Enterprise lookup</h3><span>Registered tool</span></div>
          <div className="search-tool"><input aria-label="Customer search" value={customerQuery}
            onChange={e => setCustomerQuery(e.target.value)} placeholder="Customer or company name" />
            <button onClick={searchCustomer} disabled={!customerQuery.trim() || busy}>Search</button></div>
          {toolResult && <pre className="tool-result">{toolResult}</pre>}
          <p className="footnote">Search uses the mock customer service through the Tool Gateway.</p>

          {['DRAFT', 'MORE_INFORMATION_REQUIRED'].includes(application.status) && <button className="primary full submit-button" onClick={propose} disabled={busy}>
            Review proposed submission
          </button>}
          {canReview && availableActions.some(action => action.requiresReviewer) &&
            <div className="review-actions">
              {availableActions.filter(action => action.requiresReviewer).map((action, index) =>
                <button className={index === 0 ? 'primary full' : 'secondary full'} key={action.action}
                  onClick={() => reviewAction(action.action)}>{action.label}</button>)}
            </div>}
        </div>
      </>}
      </>}
    </aside>
    {confirming && proposal && <div className="modal-backdrop" role="presentation">
      <section className="confirm-modal" role="dialog" aria-modal="true" aria-labelledby="confirm-title">
        <div className="modal-symbol">↗</div><h2 id="confirm-title">Confirm submission?</h2>
        <p>This will send the reviewed application to the workflow system. The workflow system will determine the next steps; AWP does not approve or reject applications.</p>
        <div className="confirm-summary"><b>Proposed action</b><span>Submit {application?.fields.companyName as string || application?.fields.applicantName as string || 'application'} for human review</span></div>
        <div className="modal-actions"><button className="secondary" onClick={rejectProposal} disabled={busy}>Cancel proposal</button>
          <button className="primary" onClick={confirmProposal} disabled={busy}>{busy ? 'Submitting…' : 'Confirm and submit'}</button></div>
      </section>
    </div>}
  </div>
}
