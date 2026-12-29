import { ApiError } from '../../../api/client'

export type PriceAlertProblem = 'checkFields' | 'notFound' | 'conflict' | 'saveFailed'

/** What a failed change means for the farmer: a key in priceAlerts.json (problem.*). */
export function problemKey(error: unknown): PriceAlertProblem {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'conflict'
  }
  return 'saveFailed'
}
