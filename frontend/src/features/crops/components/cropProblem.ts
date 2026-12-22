import { ApiError } from '../../../api/client'

/** What a failed save means for the farmer: a key in crops.json (problem.*). */
export function problemKey(error: unknown): 'checkFields' | 'finished' | 'notFound' | 'saveFailed' {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'finished'
  }
  return 'saveFailed'
}
