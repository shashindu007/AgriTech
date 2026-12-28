import { z } from 'zod'

/** Why a request is refused or a badge is removed. The same limit as on the server. */
export const reasonSchema = z.object({ reason: z.string().trim().min(1).max(500) })

export type ReasonValues = z.infer<typeof reasonSchema>
