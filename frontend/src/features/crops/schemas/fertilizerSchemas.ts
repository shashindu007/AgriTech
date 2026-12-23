// Form rules for fertilizer use (ATC-019): type, amount, unit, date and an optional cost.
// Saved as a FERTILIZING activity with an input usage; the cost becomes an expense.
import { z } from 'zod'
import { todayInSriLanka } from '../../../lib/format'
import { isQuantity } from '../../../lib/quantity'
import { LIMITS, isMoney, message, required } from './amounts'

export const fertilizerSchema = z.object({
  productName: z
    .string()
    .trim()
    .min(1, message('productRequired'))
    .max(LIMITS.product, message('productTooLong')),
  quantity: z
    .string()
    .trim()
    .min(1, message('quantityRequired'))
    .refine(isQuantity, message('quantityInvalid')),
  unitId: required('unitRequired'),
  applicationDate: required('dateRequired').refine(
    (date) => date <= todayInSriLanka(),
    message('dateInFuture'),
  ),
  costLkr: z.string().trim().refine(isMoney, message('amountInvalid')),
})

export type FertilizerValues = z.infer<typeof fertilizerSchema>
