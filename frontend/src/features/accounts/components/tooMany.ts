import { ApiError } from '../../../api/client'

/** The server stopped this request, because too many came from here (ATC-100): waiting helps */
export const isTooMany = (error: unknown): boolean =>
  error instanceof ApiError && error.status === 429
