// Form rules of the offer and order history (ATC-075). The message is a key in admin.json
// (trades.error.*).
import { z } from 'zod'
import { TRADE_KINDS } from '../api/tradeQueries'

/** Also used for the number in the page address */
export const isRecordNumber = (value: string) => /^[1-9]\d{0,17}$/.test(value)

export const tradeSearchSchema = z.object({
  kind: z.enum(TRADE_KINDS),
  id: z.string().trim().refine(isRecordNumber, { message: 'number' }),
})

export type TradeSearch = z.infer<typeof tradeSearchSchema>
