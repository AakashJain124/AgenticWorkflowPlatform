import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import ProviderTypes from './ProviderTypes'
import helpDesk from '../../config/providers/help-desk.json?raw'
import { checkReply, parseProviderFile, previewOf, providerProblems, toProviderDraft, toProviderFile } from './providerDraft'

const pega = { id: 'PEGA', name: 'Pega', description: '', exampleUrl: '', testPath: '/', needsConnection: true, ready: false }
let downloaded: Blob[]
beforeEach(() => {
  downloaded = []
  URL.createObjectURL = vi.fn((blob: Blob) => { downloaded.push(blob); return 'blob:x' }) as typeof URL.createObjectURL
  URL.revokeObjectURL = vi.fn()
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
})
afterEach(() => { cleanup(); vi.restoreAllMocks() })
const click = (name: string | RegExp) => fireEvent.click(screen.getByRole('button', { name }))
const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })
const show = () => render(<ProviderTypes providers={[pega]} connections={[]} onDirtyChange={vi.fn()} leave={go => go()} />)

it('writes the sample file back exactly as it was', () => {
  const draft = toProviderDraft(parseProviderFile(helpDesk))
  expect(`${JSON.stringify(toProviderFile(draft), null, 2)}\n`).toBe(helpDesk.replaceAll('\r\n', '\n'))
  expect(providerProblems(draft, [], false)).toEqual([])
})
it('refuses a file with settings it would lose', () => {
  expect(() => parseProviderFile('{')).toThrow('not valid JSON')
  expect(() => parseProviderFile(JSON.stringify({ ...JSON.parse(helpDesk), retries: 3 }))).toThrow('does not match')
})
it('previews both steps and checks a pasted reply', () => {
  const draft = toProviderDraft(JSON.parse(helpDesk))
  const call = (id: string) => draft.calls.find(item => item.id === id)!
  expect(previewOf(call('APPROVE'))).toMatch(/Step 1\nGET \/api\/cases\/CASE-1042[\s\S]*Step 2\nPOST [\s\S]*If-Match: "v3"[\s\S]*"decision": "approved"/)
  expect(checkReply(draft, call('createCase'), '{"result":{"id":"C-1","state":"queued"}}').map(check => check.detail)).toEqual(['C-1', 'queued means READY_FOR_REVIEW'])
  expect(checkReply(draft, call('createCase'), '{"result":{"state":"odd"}}').every(check => !check.ok)).toBe(true)
})
it('lists files beside Java providers, and downloads an edited type', async () => {
  show()
  expect(screen.getByText('PEGA').closest('tr')).toHaveTextContent('Java code')
  click('Edit Help Desk')
  fireEvent.click(within(screen.getByRole('group', { name: 'Calls' })).getByRole('button', { name: /^Approve/ }))
  type('Path, step 2', '/api/v2/decision')
  type('Fixed text for decision', 'yes')
  type('Platform status for queued', '')
  click('Download JSON')
  expect(screen.getByRole('alert')).toHaveTextContent('Match every status')
  expect(downloaded).toHaveLength(0)
  type('Platform status for queued', 'DRAFT')
  click('Download JSON')
  expect(screen.getByText(/Downloaded help-desk.json/)).toBeInTheDocument()
  const file = JSON.parse(await downloaded[0].text())
  expect(file.configuration.actions[2].steps[1]).toMatchObject({ path: '/api/v2/decision', body: { decision: 'yes' } })
  expect(file.configuration.statuses.queued).toBe('DRAFT')
})
it('does not let a new type reuse an existing ID', () => {
  show()
  click(/add provider type/i)
  type('Name', 'Pega')
  click('Download JSON')
  expect(screen.getByRole('alert')).toHaveTextContent('PEGA is already in use')
})
