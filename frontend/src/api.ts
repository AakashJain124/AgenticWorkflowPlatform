export type ProcessInfo = { processId: string; name: string; description: string }
export type Message = { id: string; role: 'USER' | 'ASSISTANT'; content: string; createdAt: string }
export type Conversation = { id: string; processId: string; messages: Message[] }
export type Application = {
  id: string; processId: string; status: string; createdBy?: string; fields: Record<string, unknown>
  fieldProvenance?: Record<string, { source: string; verificationStatus: string }>
  missingRequiredFields?: string[]; missingRequiredDocuments?: string[]
  documents?: Array<{ documentId: string; filename: string; documentType: string; extractionStatus: string }>
}
export type ProcessDefinition = ProcessInfo & {
  requiredFields: Array<{ name: string; label: string; type: string }>
  requiredDocuments: string[]
}
export type AgentActivityEvent = {
  id: string
  runId: string
  sequenceNumber: number
  iteration: number
  eventType: string
  status: string
  summary: string
  toolId: string
  details: Record<string, unknown>
  createdAt: string
}
export type Proposal = { id: string; applicationId: string; status: string }

let username = 'employee'
let password = 'demo'
export function setIdentity(user: string, pass = 'demo') {
  username = user
  password = pass
}
export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Authorization', `Basic ${btoa(`${username}:${password}`)}`)
  if (init.body && !(init.body instanceof FormData)) headers.set('Content-Type', 'application/json')
  const response = await fetch(`/api${path}`, { ...init, headers })
  const text = await response.text()
  const body = text ? JSON.parse(text) : undefined
  if (!response.ok) throw new Error(body?.error ?? `Request failed (${response.status})`)
  return body as T
}
