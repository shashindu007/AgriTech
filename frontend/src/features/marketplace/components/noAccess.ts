import { ApiError } from '../../../api/client'

/** The server refused: not signed in (401), or signed in with another role (403). */
export function isNoAccess(error: Error | null) {
  return error instanceof ApiError && (error.status === 401 || error.status === 403)
}
