import { ApiError } from '../api/client'
import type { FieldPath, FieldValues, UseFormReturn } from 'react-hook-form'

/**
 * Marks the fields the server refused and moves to the first one on the screen, so a keyboard or
 * screen-reader user is at the mistake (ATC-102). The form library does this only for mistakes it
 * finds itself. The server names the fields in any order. Only the fields of this form are used,
 * so another open form with the same field names does not matter.
 */
export function markRefusedFields<Values extends FieldValues>(
  { setError, getFieldState }: Pick<UseFormReturn<Values>, 'setError' | 'getFieldState'>,
  names: readonly FieldPath<Values>[],
  message: string | ((name: FieldPath<Values>) => string),
) {
  names.forEach((name) =>
    setError(name, { message: typeof message === 'string' ? message : message(name) }),
  )
  const [first] = names
    .map((name) => getFieldState(name).error?.ref)
    .filter((field) => field instanceof HTMLElement)
    .sort((a, b) => (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING ? -1 : 1))
  first?.focus()
}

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
