import { ApiError } from '../../../api/client'

export { invalidFields } from '../../../lib/refusedFields'

/** The name was approved for a dealer or officer, so the server refused a new one (ATC-091). */
export function isNameLocked(error: unknown): boolean {
  return error instanceof ApiError && error.status === 409
}
