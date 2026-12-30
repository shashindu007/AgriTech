// Why a dealer cancels an order (ATC-083). The server checks the same. Each message is a key in
// dealerOrders.json (cancel.error.*).
import { z } from 'zod'

/** As on the server */
export const REASON_MAX = 500

export type ReasonErrorKey = 'required' | 'tooLong' | 'notAccepted'

const message = (key: ReasonErrorKey) => ({ message: key })

export const cancelReasonSchema = z.object({
  reason: z.string().trim().min(1, message('required')).max(REASON_MAX, message('tooLong')),
})

export type CancelReasonValues = z.infer<typeof cancelReasonSchema>
