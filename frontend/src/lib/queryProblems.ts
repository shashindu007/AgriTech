import type { UseQueryResult } from '@tanstack/react-query'
import { ApiError } from '../api/client'

/** The server refused: not signed in (401), or signed in with another role (403). */
export function isNoAccess(error: Error | null) {
  return error instanceof ApiError && (error.status === 401 || error.status === 403)
}

/**
 * The last reload failed, but what was loaded before is still here (ATC-103). A page keeps showing
 * it, with an {@link OldDataNotice}. Never after a 401 or 403: then the user may not see it any more.
 */
export function hasOldData(query: Pick<UseQueryResult, 'data' | 'error'>) {
  return query.error !== null && query.data !== undefined && !isNoAccess(query.error)
}
