// The one place where the website talks to the server. Every screen uses `api` (usually through
// TanStack Query), so tokens, the refresh cookie and error handling are written only once.
//
// What a request does:
// 1. adds "Authorization: Bearer <access token>" when someone is signed in;
// 2. sends cookies (credentials: 'include') so the HttpOnly refresh cookie goes with it;
// 3. on 401, asks for a new access token ONCE and repeats the request ONCE, but never for another
//    user (see refreshAccessToken);
// 4. turns any failure into an ApiError, so screens handle errors the same way.
import { useSessionStore } from '../stores/session'
import type { components } from './generated/schema'

// Swaps the refresh cookie for a new access token (ATC-002).
export const REFRESH_URL = '/api/accounts/auth/refresh'

// A 401 from these means "wrong details" or "no valid refresh cookie", not "access token expired",
// so the client must not try to refresh. Sign-in and register are the real paths from
// SecurityConfig; anything under /api/accounts/auth/ covers refresh and sign-out (ATC-002).
const NO_REFRESH_PATHS = new Set(['/api/accounts/sign-in', '/api/accounts/register', REFRESH_URL])
const NO_REFRESH_PREFIXES = ['/api/accounts/auth/', '/api/accounts/register/']

function isAuthPath(path: string): boolean {
  const pathOnly = path.split('?')[0]
  return (
    NO_REFRESH_PATHS.has(pathOnly) ||
    NO_REFRESH_PREFIXES.some((prefix) => pathOnly.startsWith(prefix))
  )
}

export class ApiError extends Error {
  // 0 means the server was not reached (no internet, server down).
  readonly status: number
  // Machine-readable code from the server's error body, if it sends one.
  readonly code: string | undefined
  // The parsed error body, for screens that show field errors.
  readonly body: unknown

  constructor(status: number, message: string, code?: string, body?: unknown) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.body = body
  }
}

type RequestOptions = {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  signal?: AbortSignal
}

/**
 * renewed = a new access token for the same user;
 * changed = the cookie now belongs to another user, because they signed in in another tab;
 * failed = the server said no: the user is signed out;
 * unreachable = nobody could say, so the user stays signed in.
 */
type Refresh = 'renewed' | 'changed' | 'failed' | 'unreachable'

// While one refresh is running, other requests that get 401 wait for it instead of starting their own.
let refreshInFlight: Promise<Refresh> | null = null

// Throws away the data that was loaded for the user before (main.tsx: the TanStack Query cache)
let forgetLoadedData: () => void = () => {}

/** Called once when the app starts, with what clears the data of the last user. */
export function onUserChange(forget: () => void) {
  forgetLoadedData = forget
}

/**
 * Asks for a new access token with the refresh cookie. Also used when the website opens, to find
 * out whether a session is still open. Only a clear "no" from the server signs the user out: with
 * a lost connection the session is still there, so the next try can work.
 *
 * All tabs share one refresh cookie. When someone else signed in in another tab, the answer is for
 * them: then the data of the last user is thrown away at once.
 */
export async function refreshAccessToken(): Promise<boolean> {
  const result = await refresh()
  return result === 'renewed' || result === 'changed'
}

function refresh(): Promise<Refresh> {
  refreshInFlight ??= (async (): Promise<Refresh> => {
    const session = useSessionStore.getState()
    try {
      const response = await fetch(REFRESH_URL, { method: 'POST', credentials: 'include' })
      // Too many requests (429) is no answer either: the session is still there
      if (response.status >= 500 || response.status === 429) {
        reportUnreachable()
        return 'unreachable'
      }
      const data = response.ok
        ? ((await response.json()) as components['schemas']['SignedInResponse'])
        : null
      if (!data?.accessToken) {
        session.clear()
        return 'failed'
      }
      // The user before this answer; null when the website just opened
      const before = useSessionStore.getState().user?.id
      const changed = before !== undefined && data.user?.id !== before
      if (changed) {
        forgetLoadedData()
      }
      if (data.user) {
        session.signIn(data.accessToken, data.user)
      } else {
        session.setAccessToken(data.accessToken)
      }
      return changed ? 'changed' : 'renewed'
    } catch {
      reportUnreachable()
      return 'unreachable'
    } finally {
      refreshInFlight = null
    }
  })()
  return refreshInFlight
}

/** Someone who is signed in stays signed in; otherwise the website cannot know yet. */
function reportUnreachable() {
  const session = useSessionStore.getState()
  if (session.status !== 'signedIn') {
    session.setUnreachable()
  }
}

async function send(path: string, options: RequestOptions): Promise<Response> {
  const headers = new Headers({ Accept: 'application/json' })
  const token = useSessionStore.getState().accessToken
  // Not on sign-in, refresh and sign-out: the server would refuse an expired token there before
  // it looks at the password or the cookie
  if (token && !isAuthPath(path)) {
    headers.set('Authorization', `Bearer ${token}`)
  }
  let body: string | FormData | undefined
  if (options.body instanceof FormData) {
    // No Content-Type here: the browser adds "multipart/form-data" with the boundary itself
    body = options.body
  } else if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json')
    body = JSON.stringify(options.body)
  }

  try {
    return await fetch(path, {
      method: options.method ?? 'GET',
      headers,
      body,
      credentials: 'include',
      signal: options.signal,
    })
  } catch (error) {
    // A cancelled request (TanStack Query does this when a screen closes) is not an error to show.
    // Check the signal first: when abort() is given a custom reason, fetch rejects with that
    // reason instead of a DOMException.
    if (options.signal?.aborted || (error instanceof DOMException && error.name === 'AbortError')) {
      throw error
    }
    throw new ApiError(0, 'The server could not be reached.', 'NETWORK_ERROR')
  }
}

// Reads the error body. Spring sends "problem details": { title, detail, status, ... }.
async function toApiError(response: Response): Promise<ApiError> {
  let body: unknown = null
  try {
    body = await response.json()
  } catch {
    // No JSON body (for example a proxy error page); fall back to the status text.
  }
  const problem = (body ?? {}) as { title?: string; detail?: string; code?: string }
  const message =
    problem.detail ??
    problem.title ??
    (response.statusText || `Request failed (${response.status})`)
  return new ApiError(response.status, message, problem.code, body)
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  // Who the request is for. Another tab can change the user while it is on its way.
  const sentFor = useSessionStore.getState().user?.id
  let response = await send(path, options)

  if (response.status === 401 && !isAuthPath(path)) {
    const renewal = await refresh()
    const nowFor = useSessionStore.getState().user?.id
    // Also when another request already did the refresh that changed the user
    if (renewal === 'changed' || (sentFor !== undefined && nowFor !== sentFor)) {
      // The request was meant for the last user: never send it again as someone else
      throw new ApiError(401, 'Someone else signed in on this browser.', 'USER_CHANGED')
    }
    if (renewal === 'unreachable') {
      // Not a 401: the user is still signed in, so pages keep their data and open forms (ATC-103)
      throw new ApiError(0, 'The server could not be reached.', 'NETWORK_ERROR')
    }
    if (renewal === 'renewed') {
      response = await send(path, options)
    }
  }

  if (!response.ok) {
    throw await toApiError(response)
  }
  // 204 No Content (for example after DELETE) has no body.
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

export const api = {
  get: <T>(path: string, signal?: AbortSignal) => request<T>(path, { signal }),
  post: <T>(path: string, body?: unknown) => request<T>(path, { method: 'POST', body }),
  /** Sends a file (FormData) as multipart/form-data, for example a CSV upload. */
  upload: <T>(path: string, form: FormData) => request<T>(path, { method: 'POST', body: form }),
  put: <T>(path: string, body?: unknown) => request<T>(path, { method: 'PUT', body }),
  patch: <T>(path: string, body?: unknown) => request<T>(path, { method: 'PATCH', body }),
  delete: <T = void>(path: string, body?: unknown) => request<T>(path, { method: 'DELETE', body }),
}
