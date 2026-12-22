import { ApiError } from '../../../api/client'

/** The fields the server did not accept (400), or none for any other failure. */
export function invalidFields(error: unknown): string[] {
  if (!(error instanceof ApiError) || error.code !== 'VALIDATION_FAILED') {
    return []
  }
  const body = error.body as { errors?: { field?: string }[] } | null
  return (body?.errors ?? []).flatMap(({ field }) => (field ? [field] : []))
}

/** The server asks for the check of the Sinhala safety wording (ATC-046). */
export function asksForSafetyCheck(error: unknown): boolean {
  return invalidFields(error).includes('safetyWordingChecked')
}
