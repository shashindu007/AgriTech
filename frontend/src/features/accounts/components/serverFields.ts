import { ApiError } from '../../../api/client'

/**
 * The form fields that a 400 answer names; none for any other failure. The server puts some
 * fields in groups ("account.email"), the forms do not ("email").
 */
export function invalidFields(error: unknown): string[] {
  if (!(error instanceof ApiError) || error.code !== 'VALIDATION_FAILED') {
    return []
  }
  const errors = (error.body as { errors?: { field?: string }[] } | null)?.errors ?? []
  return errors.map(({ field }) => field?.split('.').at(-1) ?? '')
}

/** The name was approved for a dealer or officer, so the server refused a new one (ATC-091). */
export function isNameLocked(error: unknown): boolean {
  return error instanceof ApiError && error.status === 409
}
