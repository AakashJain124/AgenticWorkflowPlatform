export type StepJson = {
  method: string; path: string; headers?: Record<string, string>; body?: Record<string, string>; read?: Record<string, string>
}
export type ActionJson = { action: string; label: string; from: string[]; reviewersOnly: boolean; steps: StepJson[] }
/** One file in config/providers. */
export type ProviderFile = {
  providerId: string
  name: string
  configuration: {
    description: string; testPath: string
    createCase: { steps: StepJson[] }; getCase: { steps: StepJson[] }; updateCase: { steps: StepJson[] }
    actions: ActionJson[]
    statuses: Record<string, string>
  }
}
export type SendRow = { key: number; name: string; value: string; where: 'headers' | 'body' }
export type StepDraft = { key: number; method: string; path: string; send: SendRow[]; read: Record<string, string> }
/** A case call or an action. `action` is null for the three case calls. */
export type CallDraft = { id: string; title: string; steps: StepDraft[]; action: Pick<ActionJson, 'from' | 'reviewersOnly'> | null }
export type ProviderDraft = {
  providerId: string; name: string; description: string; testPath: string
  calls: CallDraft[]
  statuses: Array<{ key: number; from: string; to: string }>
}

export const PLATFORM_STATUSES = ['DRAFT', 'DATA_COLLECTION', 'READY_FOR_REVIEW', 'UNDER_REVIEW', 'MORE_INFORMATION_REQUIRED', 'APPROVED', 'REJECTED']
export const READS = [['caseId', 'Case ID'], ['status', 'Status'], ['fields', 'Field values'], ['version', 'Version tag']]
export const VALUES = [
  ['{{process.caseType}}', 'Case type (set per process)'], ['{{process.name}}', 'Process name'], ['{{application.id}}', 'Application ID'],
  ['{{application.fields}}', 'All application fields'], ['{{case.id}}', 'Case ID'], ['{{user.name}}', 'Person taking the action'],
  ['{{steps.version}}', 'Version tag from an earlier step'],
]
const CASE_CALLS = [['createCase', 'Create a case'], ['getCase', 'Read a case'], ['updateCase', 'Update a case']] as const

let nextKey = 0
export const newKey = () => ++nextKey
export const newStep = (method = 'GET', path = '/'): StepDraft => ({ key: newKey(), method, path, send: [], read: {} })

const toStep = (step: StepJson): StepDraft => ({
  key: newKey(), method: step.method, path: step.path, read: { ...step.read },
  send: (['headers', 'body'] as const).flatMap(where => Object.entries(step[where] ?? {}).map(([name, value]) => ({ key: newKey(), name, value, where }))),
})
const fromStep = (step: StepDraft): StepJson => {
  const pack = (where: SendRow['where']) => {
    const rows = step.send.filter(row => row.where === where)
    return rows.length ? { [where]: Object.fromEntries(rows.map(row => [row.name.trim(), row.value])) } : {}
  }
  const read = Object.fromEntries(READS.map(([id]) => [id, (step.read[id] ?? '').trim()]).filter(([, at]) => at))
  return { method: step.method, path: step.path.trim(), ...pack('headers'), ...pack('body'), ...(Object.keys(read).length ? { read } : {}) }
}

export const toProviderDraft = ({ providerId, name, configuration }: ProviderFile): ProviderDraft => ({
  providerId, name, description: configuration.description, testPath: configuration.testPath,
  calls: [
    ...CASE_CALLS.map(([id, title]) => ({ id, title, action: null, steps: configuration[id].steps.map(toStep) })),
    ...configuration.actions.map(({ action, label, from, reviewersOnly, steps }) => ({ id: action, title: label, action: { from, reviewersOnly }, steps: steps.map(toStep) })),
  ],
  statuses: Object.entries(configuration.statuses).map(([from, to]) => ({ key: newKey(), from, to })),
})

export const toProviderFile = (draft: ProviderDraft): ProviderFile => {
  const steps = (id: string) => ({ steps: draft.calls.find(call => call.id === id)!.steps.map(fromStep) })
  return {
    providerId: draft.providerId, name: draft.name.trim(),
    configuration: {
      description: draft.description.trim(), testPath: draft.testPath.trim(),
      createCase: steps('createCase'), getCase: steps('getCase'), updateCase: steps('updateCase'),
      actions: draft.calls.flatMap(call => call.action ? [{ action: call.id, label: call.title, ...call.action, steps: call.steps.map(fromStep) }] : []),
      statuses: Object.fromEntries(draft.statuses.map(({ from, to }) => [from.trim(), to])),
    },
  }
}

export const emptyProvider = (): ProviderDraft => {
  const action = (id: string, title: string, from: string[], reviewersOnly: boolean): CallDraft =>
    ({ id, title, action: { from, reviewersOnly }, steps: [newStep('POST', '/{{case.id}}')] })
  return {
    providerId: '', name: '', description: '', testPath: '/',
    calls: [
      { id: 'createCase', title: 'Create a case', action: null, steps: [newStep('POST')] },
      { id: 'getCase', title: 'Read a case', action: null, steps: [newStep('GET', '/{{case.id}}')] },
      { id: 'updateCase', title: 'Update a case', action: null, steps: [newStep('PATCH', '/{{case.id}}')] },
      action('SUBMIT_FOR_REVIEW', 'Submit for review', ['DRAFT', 'DATA_COLLECTION'], false),
      action('START_REVIEW', 'Start review', ['READY_FOR_REVIEW'], true),
      action('APPROVE', 'Approve', ['UNDER_REVIEW'], true),
      action('REJECT', 'Reject', ['UNDER_REVIEW'], true),
      action('REQUEST_INFORMATION', 'Request more information', ['UNDER_REVIEW'], true),
      action('RESUBMIT', 'Resubmit for review', ['MORE_INFORMATION_REQUIRED'], false),
    ],
    statuses: [],
  }
}

const sorted = (value: unknown): unknown => Array.isArray(value) ? value.map(sorted) : value && typeof value === 'object'
  ? Object.fromEntries(Object.entries(value).sort(([a], [b]) => a < b ? -1 : 1).map(([key, item]) => [key, sorted(item)])) : value

/** Reads an imported file. Refuses one this screen could not write back unchanged, so no setting is lost silently. */
export const parseProviderFile = (text: string): ProviderFile => {
  let file: ProviderFile
  try { file = JSON.parse(text) } catch { throw new Error('This file is not valid JSON.') }
  let same = false
  try {
    const draft = toProviderDraft(file)
    same = JSON.stringify(sorted(toProviderFile(draft))) === JSON.stringify(sorted(file))
      && draft.calls.every(call => call.steps.every(step => step.send.every(row => typeof row.value === 'string')))
  } catch { /* Reported below. */ }
  if (!same) throw new Error('This file does not match the provider type format. Compare it with config/providers/help-desk.json.')
  return file
}

export const providerProblems = (draft: ProviderDraft, existingIds: string[], isNew: boolean) => {
  const problems: string[] = []
  const badPath = (path: string) => !/^\/(?!\/)\S*$/.test(path.trim())
  const repeated = (names: string[]) => new Set(names).size < names.length
  if (!draft.name.trim()) problems.push('Enter a name.')
  if (!/^[A-Z][A-Z0-9_]{1,39}$/.test(draft.providerId)) problems.push('Provider ID must start with a letter and use only capital letters, digits and underscores, up to 40 characters.')
  else if (isNew && existingIds.includes(draft.providerId)) problems.push(`Provider ID ${draft.providerId} is already in use.`)
  if (badPath(draft.testPath)) problems.push('Test path must start with one / and have no spaces.')
  for (const call of draft.calls) {
    if (call.steps.some(step => badPath(step.path))) problems.push(`${call.title}: every path must start with one / and have no spaces.`)
    if (call.steps.some(step => step.send.some(row => !row.name.trim()))) problems.push(`${call.title}: give every value a name.`)
    else if (call.steps.some(step => repeated(step.send.map(row => `${row.where} ${row.name.trim()}`)))) problems.push(`${call.title}: a name is used twice.`)
  }
  if (!draft.calls[0].steps.some(step => step.read.caseId?.trim())) problems.push('Create a case: say where to find the case ID in the reply.')
  if (draft.statuses.some(row => !row.from.trim() || !row.to)) problems.push('Match every status, or remove the ones you do not need.')
  if (repeated(draft.statuses.map(row => row.from.trim()))) problems.push('A system status is listed twice.')
  return problems
}

const SAMPLE: Record<string, unknown> = {
  '{{process.caseType}}': 'loan-request', '{{process.name}}': 'Loan Application', '{{application.id}}': 'a41f-7c02',
  '{{application.fields}}': { applicantName: 'Taylor Example', loanAmount: 25000 }, '{{case.id}}': 'CASE-1042',
  '{{user.name}}': 'reviewer', '{{steps.version}}': '"v3"',
}
export const previewOf = (call: CallDraft) => call.steps.map((step, index) => {
  const { method, path, headers = {}, body } = fromStep(step)
  return [
    ...(call.steps.length > 1 ? [`Step ${index + 1}`] : []),
    `${method} ${path.replace(/\{\{[^}]+\}\}/g, hole => String(SAMPLE[hole] ?? hole))}`,
    'Authorization: (from the connection)',
    ...Object.entries(headers).map(([name, value]) => `${name}: ${SAMPLE[value] ?? value}`),
    ...(body ? ['', JSON.stringify(Object.fromEntries(Object.entries(body).map(([name, value]) => [name, SAMPLE[value] ?? value])), null, 2)] : []),
  ].join('\n')
}).join('\n\n')

/** Finds a value by JSON Pointer, such as /result/id. */
const at = (reply: unknown, pointer: string) => pointer.split('/').slice(1)
  .map(part => part.replaceAll('~1', '/').replaceAll('~0', '~'))
  .reduce<unknown>((value, part) => value && typeof value === 'object' && Object.hasOwn(value, part) ? (value as Record<string, unknown>)[part] : undefined, reply)

export type ReplyCheck = { name: string; ok: boolean; detail: string }
/** Applies the selected call's "take from the reply" settings to a pasted reply. Nothing is sent anywhere. */
export const checkReply = (draft: ProviderDraft, call: CallDraft, text: string): ReplyCheck[] => {
  let reply: unknown
  try { reply = JSON.parse(text) } catch { return [{ name: 'Reply', ok: false, detail: 'This is not valid JSON.' }] }
  const read = call.steps[call.steps.length - 1].read
  const checks = READS.filter(([id]) => read[id]?.trim()).map(([id, name]) => {
    const place = read[id].trim()
    if (place.startsWith('header:')) return { name, ok: true, detail: `Comes from the ${place.slice(7)} header, which is not part of a pasted reply.` }
    const value = place.startsWith('/') ? at(reply, place) : undefined
    if (value === undefined || value === null) return { name, ok: false, detail: `Nothing found at ${place}` }
    if (id !== 'status') return { name, ok: true, detail: typeof value === 'object' ? JSON.stringify(value) : String(value) }
    const match = draft.statuses.find(row => row.from.trim() === String(value))?.to
    return { name, ok: !!match, detail: match ? `${value} means ${match}` : `${value} is not matched to a platform status` }
  })
  return checks.length ? checks : [{ name: 'Reply', ok: false, detail: 'This call does not take anything from the reply yet.' }]
}
