import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import AdminPortal from './AdminPortal'
import { fieldNameFrom, toDraft, toPayload } from './processDraft'

const loan = () => ({
  processId: 'LOAN_APPLICATION', name: 'Loan Application', description: 'Prepare a loan.', workflowProvider: 'MOCK',
  requiredFields: [{ name: 'applicantName', label: 'Applicant name', type: 'string', required: true, hint: 'Full legal name' },
    { name: 'loanAmount', label: 'Loan amount', type: 'number', required: true }],
  optionalFields: [], requiredDocuments: ['IDENTITY_DOCUMENT'], capabilities: ['CREATE_APPLICATION'],
  enabledTools: ['CUSTOMER_SEARCH'], humanReviewRequired: true, retentionDays: 30,
})
const tool = { toolId: 'CUSTOMER_SEARCH', name: 'Search customer', description: 'Find customers.', providerType: 'MOCK_API' }
let stored: Array<Record<string, unknown>>
let writes: Array<{ url: string; method: string; body: ReturnType<typeof toPayload> }>

beforeEach(() => {
  stored = [loan()]; writes = []
  vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit) => {
    if (init.method) {
      const body = JSON.parse(init.body as string)
      writes.push({ url, method: init.method, body })
      const { definition, ...rest } = body
      stored = [...stored.filter(item => item.processId !== body.processId), { ...definition, ...rest }]
      return { ok: true, text: async () => '{}' }
    }
    const data = url.endsWith('/processes') ? stored : url.endsWith('/tools') ? [tool]
      : url.endsWith('/providers') ? [{ id: 'MOCK', name: 'Mock workflow', needsConnection: false, ready: true }] : []
    return { ok: true, text: async () => JSON.stringify(data) }
  }))
})
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.restoreAllMocks() })

const open = async () => {
  const onBack = vi.fn()
  render(<AdminPortal onBack={onBack} />)
  await screen.findByRole('heading', { level: 1, name: 'Loan Application' })
  return onBack
}
const click = (name: string | RegExp) => fireEvent.click(screen.getByRole('button', { name }))

describe('process draft', () => {
  it('keeps settings the form does not edit', () => {
    const { definition } = toPayload(toDraft(loan()))
    expect(definition).toMatchObject({ retentionDays: 30, requiredFields: loan().requiredFields })
  })
  it('creates valid, unique field names', () => {
    expect(fieldNameFrom('Loan purpose', [])).toBe('loanPurpose')
    expect(fieldNameFrom('Loan purpose', ['loanPurpose'])).toBe('loanPurpose2')
    expect(fieldNameFrom('2nd contact', [])).toBe('field2ndContact')
  })
})

describe('process builder', () => {
  it('saves edits, a new field and a document, and shows them in the preview', async () => {
    await open()
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled()
    fireEvent.change(screen.getByLabelText('Label of applicantName'), { target: { value: 'Full name' } })
    click(/add field/i)
    fireEvent.change(screen.getByLabelText('Label of newField'), { target: { value: 'Loan purpose' } })
    fireEvent.change(screen.getByLabelText('New document'), { target: { value: 'Income evidence' } })
    fireEvent.keyDown(screen.getByLabelText('New document'), { key: 'Enter' })
    expect(within(screen.getByLabelText('Employee preview')).getByText('Loan purpose')).toBeInTheDocument()
    click('Save changes')
    expect(await screen.findByText('Process saved.')).toBeInTheDocument()
    expect(writes).toHaveLength(1)
    expect(writes[0]).toMatchObject({ url: '/api/admin/processes/LOAN_APPLICATION', method: 'PUT' })
    expect(writes[0].body.definition.requiredFields.map(f => [f.name, f.label])).toEqual([
      ['applicantName', 'Full name'], ['loanAmount', 'Loan amount'], ['loanPurpose', 'Loan purpose']])
    expect(writes[0].body.definition.requiredDocuments).toEqual(['IDENTITY_DOCUMENT', 'INCOME_EVIDENCE'])
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled())
  })
  it('moves a field to optional and reorders fields', async () => {
    await open()
    click('Move Loan amount up')
    click('JSON')
    const json = screen.getByText(/"processId"/).textContent ?? ''
    expect(json.indexOf('loanAmount')).toBeLessThan(json.indexOf('applicantName'))
    click('Form')
    fireEvent.click(screen.getByLabelText('Loan amount is required'))
    click('Save changes')
    await screen.findByText('Process saved.')
    expect(writes[0].body.definition.optionalFields.map(f => f.name)).toEqual(['loanAmount'])
  })
  it('does not overwrite an existing process when creating one', async () => {
    await open()
    click(/new process/i)
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Loan application' } })
    fireEvent.change(screen.getByLabelText('Description'), { target: { value: 'Duplicate' } })
    click('Save changes')
    expect(screen.getByRole('alert')).toHaveTextContent('LOAN_APPLICATION is already in use')
    expect(writes).toHaveLength(0)
  })
  it('asks before leaving with unsaved changes', async () => {
    const onBack = await open()
    const confirm = vi.fn(() => false)
    vi.stubGlobal('confirm', confirm)
    click('Remove Loan amount')
    click(/back to workspace/i)
    expect(confirm).toHaveBeenCalledOnce()
    expect(onBack).not.toHaveBeenCalled()
    click('Discard')
    click(/back to workspace/i)
    expect(onBack).toHaveBeenCalledOnce()
  })
})
