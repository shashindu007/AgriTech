import type { FieldPath, FieldValues, UseFormSetError } from 'react-hook-form'

/**
 * Marks the fields the server refused and moves to the first one on the screen, so a keyboard or
 * screen-reader user is at the mistake (ATC-102). The form library does this only for mistakes it
 * finds itself. The server names the fields in any order.
 */
export function markRefusedFields<Values extends FieldValues>(
  setError: UseFormSetError<Values>,
  names: readonly FieldPath<Values>[],
  message: string | ((name: FieldPath<Values>) => string),
) {
  const onScreen = Array.from(document.querySelectorAll('[name]'), (field) =>
    field.getAttribute('name'),
  )
  const first = onScreen.find((shown) => names.some((name) => name === shown)) ?? names[0]
  names.forEach((name) =>
    setError(
      name,
      { message: typeof message === 'string' ? message : message(name) },
      { shouldFocus: name === first },
    ),
  )
}
