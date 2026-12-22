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

/**
 * The same for a changed crop plan. The form already checks that the planting date is there, so
 * the server refuses that field only when a harvest was saved before it (ATC-022).
 */
export function planProblemKey(
  error: unknown,
): ReturnType<typeof problemKey> | 'plantedAfterHarvest' {
  if (error instanceof ApiError && error.status === 400) {
    const body = error.body as { errors?: { field?: string }[] } | null | undefined
    if (body?.errors?.some(({ field }) => field === 'plantingDate')) return 'plantedAfterHarvest'
  }
  return problemKey(error)
}
