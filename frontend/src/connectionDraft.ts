import { toIdentifier } from './processDraft'

export type TestStep = { name: string; status: 'OK' | 'FAILED'; detail: string }
export type AuthType = 'NONE' | 'BASIC' | 'OAUTH2_CLIENT_CREDENTIALS'
export type ConnectionRecord = {
  connectionId: string
  name: string
  providerType: string
  environment: string
  baseUrl: string
  testPath: string
  authType: AuthType
  authSettings: Record<string, string>
  lastTest: { status: 'CONNECTED' | 'SIGN_IN_FAILED' | 'FAILED'; steps: TestStep[] } | null
  lastTestedAt: string | null
}
/** A workflow system the backend has a connector for, from GET /api/admin/providers. */
export type ProviderRecord = {
  id: string; name: string; description: string; exampleUrl: string; testPath: string; needsConnection: boolean; ready: boolean
}
export type ConnectionDraft = Omit<ConnectionRecord, 'lastTest' | 'lastTestedAt'>

export const SECRET_PREFIX = 'AWP_CONNECTION_'
export const ENVIRONMENTS = [['DEVELOPMENT', 'Development'], ['TEST', 'Test'], ['STAGING', 'Staging'], ['PRODUCTION', 'Production']]
export const AUTH_TYPES: Array<[AuthType, string]> = [
  ['OAUTH2_CLIENT_CREDENTIALS', 'OAuth 2.0 client credentials'], ['BASIC', 'User name and password'], ['NONE', 'No sign-in'],
]
const SETTINGS: Record<AuthType, Array<{ key: string; label: string; optional?: boolean }>> = {
  NONE: [],
  BASIC: [{ key: 'username', label: 'User name' }, { key: 'secretVariable', label: 'Password variable' }],
  OAUTH2_CLIENT_CREDENTIALS: [
    { key: 'tokenUrl', label: 'Token URL' }, { key: 'clientId', label: 'Client ID' }, { key: 'secretVariable', label: 'Client secret variable' },
    { key: 'scope', label: 'Scope', optional: true }, { key: 'audience', label: 'Audience', optional: true },
  ],
}
export const settingsFor = (authType: AuthType) => SETTINGS[authType]

export const emptyConnection = (): ConnectionDraft => ({
  connectionId: '', name: '', providerType: '', environment: 'DEVELOPMENT', baseUrl: '', testPath: '',
  authType: 'OAUTH2_CLIENT_CREDENTIALS', authSettings: { secretVariable: SECRET_PREFIX },
})
export const toConnectionDraft = ({ lastTest, lastTestedAt, ...draft }: ConnectionRecord): ConnectionDraft => draft

export const secretVariableFor = (id: string) => `${SECRET_PREFIX}${id ? `${id.slice(0, 90)}_SECRET` : ''}`

/** Fills in the ID and secret variable from the name until someone types their own. */
export const renameConnection = (draft: ConnectionDraft, name: string): ConnectionDraft => {
  if (draft.connectionId !== toIdentifier(draft.name)) return { ...draft, name }
  return { ...changeConnectionId(draft, toIdentifier(name)), name }
}
export const changeConnectionId = (draft: ConnectionDraft, connectionId: string): ConnectionDraft => ({
  ...draft, connectionId,
  authSettings: draft.authSettings.secretVariable === secretVariableFor(draft.connectionId)
    ? { ...draft.authSettings, secretVariable: secretVariableFor(connectionId) } : draft.authSettings,
})

/** The request body for POST and PUT /api/admin/connections. Settings of other sign-in methods are left out. */
export const toConnectionPayload = (draft: ConnectionDraft): ConnectionDraft => ({
  ...draft, name: draft.name.trim(), baseUrl: draft.baseUrl.trim(), testPath: draft.testPath.trim(),
  authSettings: Object.fromEntries(SETTINGS[draft.authType]
    .map(({ key }) => [key, (draft.authSettings[key] ?? '').trim()]).filter(([, value]) => value)),
})

export const hostOf = (url: string) => {
  try { return new URL(url.trim()).hostname.toLowerCase() } catch { return '' }
}
export const isPlainHttp = (url: string) => /^http:/i.test(url.trim())
const isUrl = (url: string) => {
  try {
    const parsed = new URL(url.trim())
    return /^https?:$/.test(parsed.protocol) && !parsed.username && !parsed.password && !/[?#]/.test(url)
  } catch { return false }
}

export const connectionProblems = (draft: ConnectionDraft, existingIds: string[], isNew: boolean) => {
  const problems: string[] = []
  const { authSettings, ...rest } = toConnectionPayload(draft)
  if (!rest.name) problems.push('Enter a connection name.')
  if (!/^[A-Z][A-Z0-9_]{1,119}$/.test(rest.connectionId))
    problems.push('Connection ID must start with a letter and use only capital letters, digits and underscores.')
  else if (isNew && existingIds.includes(rest.connectionId)) problems.push(`Connection ID ${rest.connectionId} is already in use.`)
  if (!isUrl(rest.baseUrl)) problems.push('Enter the full server URL, such as https://server.example.com. Leave out sign-in details and anything after ? or #.')
  if (!/^\/[A-Za-z0-9._~/-]*$/.test(rest.testPath)) problems.push('Test path must start with / and contain only a plain path.')
  for (const { key, label, optional } of SETTINGS[rest.authType])
    if (!optional && !authSettings[key]) problems.push(`Enter the ${label.charAt(0).toLowerCase()}${label.slice(1)}.`)
  if (authSettings.tokenUrl && !isUrl(authSettings.tokenUrl)) problems.push('Enter the full token URL, without anything after ? or #.')
  if (authSettings.secretVariable && !/^AWP_CONNECTION_[A-Z0-9_]{1,100}$/.test(authSettings.secretVariable))
    problems.push(`The secret variable must be a name that starts with ${SECRET_PREFIX}, not the secret itself.`)
  return problems
}
