export type FieldType = 'string' | 'number' | 'boolean'
export type FieldRecord = { name: string; label?: string; type: string; required?: boolean; [key: string]: unknown }
export type ProcessRecord = {
  processId: string
  name: string
  description: string
  workflowProvider: string
  connectionId?: string
  requiredFields?: FieldRecord[]
  optionalFields?: FieldRecord[]
  requiredDocuments?: string[]
  capabilities?: string[]
  enabledTools?: string[]
  humanReviewRequired?: boolean
  [key: string]: unknown
}
/** `source` is the stored field. It is null for a new field, whose name still follows its label. */
export type FieldDraft = { key: string; name: string; label: string; type: string; required: boolean; source: FieldRecord | null }
export type ProcessDraft = {
  processId: string
  name: string
  description: string
  workflowProvider: string
  /** The saved workflow connection, or empty. */
  connectionId: string
  fields: FieldDraft[]
  requiredDocuments: string[]
  capabilities: string[]
  enabledTools: string[]
  humanReviewRequired: boolean
  /** Stored settings this screen does not edit. They are sent back unchanged. */
  extra: Record<string, unknown>
}

const ID_PATTERN = /^[A-Z][A-Z0-9_]{1,119}$/

export const humanize = (id: string) => {
  const words = id.replaceAll('_', ' ').toLowerCase()
  return words.charAt(0).toUpperCase() + words.slice(1)
}
export const toIdentifier = (text: string) =>
  text.trim().toUpperCase().replace(/[^A-Z0-9]+/g, '_').replace(/^_+|_+$/g, '').slice(0, 120)

export const fieldNameFrom = (label: string, taken: string[]) => {
  const words = label.match(/[A-Za-z0-9]+/g) ?? []
  const camel = words.map((word, index) => index
    ? word.charAt(0).toUpperCase() + word.slice(1)
    : word.charAt(0).toLowerCase() + word.slice(1)).join('')
  const base = (/^[A-Za-z]/.test(camel) ? camel : `field${camel}`).slice(0, 76)
  let name = base
  for (let suffix = 2; taken.includes(name); suffix++) name = `${base}${suffix}`
  return name
}

export const emptyDraft = (): ProcessDraft => ({
  processId: '', name: '', description: '', workflowProvider: 'MOCK', connectionId: '', fields: [], requiredDocuments: [],
  capabilities: ['CREATE_APPLICATION', 'UPDATE_APPLICATION', 'SUBMIT_FOR_REVIEW'],
  enabledTools: [], humanReviewRequired: true, extra: {},
})

export const toDraft = (process: ProcessRecord): ProcessDraft => {
  const { processId, name, description, workflowProvider, connectionId, requiredFields, optionalFields, requiredDocuments,
    capabilities, enabledTools, humanReviewRequired, ...extra } = process
  const convert = (required: boolean) => (field: FieldRecord): FieldDraft => ({
    key: field.name, name: field.name, label: field.label ?? humanize(field.name.replace(/([A-Z])/g, '_$1')),
    type: field.type, required, source: field,
  })
  return {
    processId, name, description, workflowProvider, connectionId: connectionId ?? '',
    fields: [...(requiredFields ?? []).map(convert(true)), ...(optionalFields ?? []).map(convert(false))],
    requiredDocuments: requiredDocuments ?? [], capabilities: capabilities ?? [], enabledTools: enabledTools ?? [],
    humanReviewRequired: humanReviewRequired ?? false, extra,
  }
}

/** The request body for POST and PUT /api/admin/processes. */
export const toPayload = (draft: ProcessDraft) => {
  const fields = (required: boolean) => draft.fields.filter(field => field.required === required)
    .map(field => ({ ...field.source, name: field.name, label: field.label.trim(), type: field.type, required }))
  return {
    processId: draft.processId,
    name: draft.name.trim(),
    description: draft.description.trim(),
    workflowProvider: draft.workflowProvider,
    definition: {
      ...draft.extra,
      ...(draft.connectionId ? { connectionId: draft.connectionId } : {}),
      requiredFields: fields(true),
      optionalFields: fields(false),
      requiredDocuments: draft.requiredDocuments,
      capabilities: draft.capabilities,
      enabledTools: draft.enabledTools,
      humanReviewRequired: draft.humanReviewRequired,
    },
  }
}

export const problemsIn = (draft: ProcessDraft, existingIds: string[], isNew: boolean) => {
  const problems: string[] = []
  if (!draft.name.trim()) problems.push('Enter a process name.')
  if (!draft.description.trim()) problems.push('Enter a description.')
  if (!ID_PATTERN.test(draft.processId))
    problems.push('Process ID must start with a letter and use only capital letters, digits and underscores.')
  // The API overwrites an existing process on POST, so a clash has to be caught here.
  else if (isNew && existingIds.includes(draft.processId)) problems.push(`Process ID ${draft.processId} is already in use.`)
  if (draft.fields.some(field => !field.label.trim())) problems.push('Give every field a label.')
  return problems
}
