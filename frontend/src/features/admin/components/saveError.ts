import { ApiError } from '../../../api/client'

/**
 * Where a failed save shows its message. The server's `code` picks the message, so it is shown in
 * the user's language (docs/rules/api.md): 409 means the English name is taken, 400 BAD_REQUEST
 * means the chosen unit was deactivated meanwhile. Anything else is a general message.
 */
export type SaveErrorKind = 'nameTaken' | 'unitInactive' | 'saveFailed'

export function saveErrorKind(error: unknown): SaveErrorKind {
  if (error instanceof ApiError) {
    if (error.status === 409) {
      return 'nameTaken'
    }
    if (error.status === 400 && error.code === 'BAD_REQUEST') {
      return 'unitInactive'
    }
  }
  return 'saveFailed'
}
