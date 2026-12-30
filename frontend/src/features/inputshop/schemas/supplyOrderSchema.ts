// Form rules for an order or an enquiry to a dealer (ATC-082). The server checks the same rules.
// Each message is a key in supplyOrders.json (form.error.*).
import { z } from 'zod'
import type { SupplyOrderKind } from '../api/placedOrders'

/** As on the server */
export const MESSAGE_MAX = 1000
/** No dealer can have more packages in stock */
const MAX_PACKAGES = 1_000_000

export const COLLECTIONS = ['PICKUP', 'DELIVERY'] as const

export type SupplyOrderErrorKey = 'quantity' | 'question' | 'tooLong'

const message = (key: SupplyOrderErrorKey) => ({ message: key })

export const isPackages = (value: string) =>
  /^\d{1,7}$/.test(value) && Number(value) > 0 && Number(value) <= MAX_PACKAGES

/** An order needs a quantity, and an enquiry needs a question. */
export const supplyOrderSchema = (kind: SupplyOrderKind) =>
  z
    .object({
      quantity: z.string().trim(),
      collection: z.enum(COLLECTIONS),
      message: z.string().trim().max(MESSAGE_MAX, message('tooLong')),
    })
    .refine((values) => kind === 'ENQUIRY' || isPackages(values.quantity), {
      ...message('quantity'),
      path: ['quantity'],
    })
    .refine((values) => kind === 'ORDER' || values.message !== '', {
      ...message('question'),
      path: ['message'],
    })

export type SupplyOrderValues = z.infer<ReturnType<typeof supplyOrderSchema>>
