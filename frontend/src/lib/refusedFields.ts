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
