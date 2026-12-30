import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import AdminPortal from './AdminPortal'
import { ConnectionRecord, connectionProblems, emptyConnection } from './connectionDraft'

const process = { processId: 'LOAN', name: 'Loan', description: 'Loan', workflowProvider: 'MOCK', requiredFields: [], requiredDocuments: [], capabilities: [] }
const providers = [
  { id: 'CAMUNDA', name: 'Camunda', description: '', exampleUrl: '', testPath: '/v2/topology', needsConnection: true, ready: false },
  { id: 'MOCK', name: 'Mock workflow', description: '', exampleUrl: '', testPath: '/', needsConnection: false, ready: true },
  { id: 'PEGA', name: 'Pega', description: '', exampleUrl: '', testPath: '/api/application/v2/casetypes', needsConnection: true, ready: false },
  { id: 'SERVICENOW', name: 'ServiceNow', description: '', exampleUrl: '', testPath: '/ping', needsConnection: true, ready: true },
]
let connections: ConnectionRecord[]
let writes: Array<{ url: string; method: string; body: Record<string, any> }>

beforeEach(() => {
  connections = []; writes = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit) => {
    if (init.method) {
      const body = init.body ? JSON.parse(init.body as string) : {}
      writes.push({ url, method: init.method, body })
      if (url.endsWith('/test')) connections = connections.map(item => ({ ...item, lastTestedAt: '2026-01-02T10:00:00Z',
        lastTest: { status: 'SIGN_IN_FAILED', steps: [{ name: 'Access token', status: 'FAILED', detail: 'HTTP 401: check the client ID and secret' }] } }))
      else if (url.includes('/connections')) connections = [{ ...body, lastTest: null, lastTestedAt: null } as ConnectionRecord]
      return { ok: true, text: async () => '{}' }
    }
    const data = url.endsWith('/processes') ? [process] : url.endsWith('/connections') ? connections : url.endsWith('/providers') ? providers : url.endsWith('/tool-hosts') ? ['pega.example'] : []
    return { ok: true, text: async () => JSON.stringify(data) }
  }))
})
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

const click = (name: string | RegExp) => fireEvent.click(screen.getByRole('button', { name }))
const type = (label: string | RegExp, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const open = async () => {
  render(<AdminPortal onBack={vi.fn()} />)
  await screen.findByRole('heading', { level: 1, name: 'Loan' })
  click('Workflow connections')
}

it('adds a connection, tests it, and lets a process use it', async () => {
  await open()
  expect(screen.getByText(/No connections yet/)).toBeInTheDocument()
  click(/add connection/i)
  click(/continue/i)
  expect(screen.getByRole('alert')).toHaveTextContent('Choose a system.')
  fireEvent.click(screen.getByRole('radio', { name: /^Pega/ }))
  click(/continue/i)
  type('Connection name', 'Pega Lending')
  type('Server URL', 'https://pega.example/prweb')
  type('Token URL', 'https://login.example/token')
  type('Client ID', 'awp')
  const checks = within(screen.getByLabelText('Connection test'))
  expect(checks.getByText('pega.example: approved')).toBeInTheDocument()
  expect(checks.getByText('login.example: not approved yet')).toBeInTheDocument()
  click(/continue/i)
  click('Save and test')
  expect(await screen.findByText('HTTP 401: check the client ID and secret')).toBeInTheDocument()
  expect(screen.getByText('Sign-in failed')).toBeInTheDocument()
  expect(writes.map(write => `${write.method} ${write.url}`)).toEqual(['POST /api/admin/connections', 'POST /api/admin/connections/PEGA_LENDING/test'])
  expect(writes[0].body).toEqual({
    connectionId: 'PEGA_LENDING', name: 'Pega Lending', providerType: 'PEGA', environment: 'DEVELOPMENT', baseUrl: 'https://pega.example/prweb',
    testPath: '/api/application/v2/casetypes', authType: 'OAUTH2_CLIENT_CREDENTIALS',
    authSettings: { tokenUrl: 'https://login.example/token', clientId: 'awp', secretVariable: 'AWP_CONNECTION_PEGA_LENDING_SECRET' },
  })

  click('Business processes')
  type('Workflow provider', 'PEGA')
  type('Connection', 'PEGA_LENDING')
  click('Save changes')
  await screen.findByText('Process saved.')
  expect(writes[2].body.definition.connectionId).toBe('PEGA_LENDING')
})

it('offers exactly the systems the backend reports', async () => {
  await open()
  expect(screen.getByText('Mock workflow')).toBeInTheDocument()
  click(/add connection/i)
  expect(screen.getAllByRole('radio').map(radio => radio.closest('label')?.textContent)).toEqual(
    ['CamundaConnector not built yet', 'PegaConnector not built yet', 'ServiceNowReady'])
  click('Business processes')
  expect(within(screen.getByLabelText('Workflow provider')).getAllByRole('option').map(option => option.textContent)).toEqual(
    ['Camunda (connector not built yet)', 'Mock workflow', 'Pega (connector not built yet)', 'ServiceNow'])
  expect(screen.queryByText(/Submitting will fail/)).not.toBeInTheDocument()
  type('Workflow provider', 'PEGA')
  expect(screen.getByText(/Submitting will fail/)).toBeInTheDocument()
})

it('asks before leaving an unfinished connection', async () => {
  const confirm = vi.fn(() => false)
  vi.stubGlobal('confirm', confirm)
  await open()
  click(/add connection/i)
  fireEvent.click(screen.getByRole('radio', { name: /^Camunda/ }))
  click('Lookup tools')
  expect(confirm).toHaveBeenCalledOnce()
  expect(screen.getByRole('heading', { level: 1, name: 'Connect to Camunda' })).toBeInTheDocument()
})

it('refuses a pasted secret and an ID that is already used', () => {
  const problems = connectionProblems({ ...emptyConnection(), name: 'A', connectionId: 'PEGA_ONE', baseUrl: 'https://pega.example', testPath: '/api',
    authType: 'BASIC', authSettings: { username: 'awp', secretVariable: 'hunter2' } }, ['PEGA_ONE'], true)
  expect(problems).toEqual(['Connection ID PEGA_ONE is already in use.', 'The secret variable must be a name that starts with AWP_CONNECTION_, not the secret itself.'])
})
