import { ApiError } from '../../../api/client'

/** What a failed save of a product means for the dealer: a key in products.json (problem.*). */
export function productProblem(error: unknown) {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 403) return 'notVerified'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'changed'
  }
  return 'saveFailed'
}
