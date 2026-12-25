// Form rules for the collection date (ATC-070) and the final quantity (ATC-071) of an order, and for
// cancelling it (ATC-074). The server checks the same. Each message is a key in marketplace.json.
import { z } from 'zod'
import { daysAfter } from '../../../lib/format'
import { isQuantity } from '../../../lib/quantity'

/** The collection is at most this many days from today, as on the server. */
export const COLLECTION_MAX_DAYS = 365

/** orders.error.* */
export type CollectionDateErrorKey = 'dateRequired' | 'dateInvalid'

const message = (key: CollectionDateErrorKey) => ({ message: key })

/** @param today today in Sri Lanka ("2026-12-25"); ISO dates sort as text in date order */
export function collectionDateSchema(today: string) {
  const lastDay = daysAfter(today, COLLECTION_MAX_DAYS)
  return z.object({
    collectionDate: z
      .string()
      .min(1, message('dateRequired'))
      .refine((date) => date === '' || (date >= today && date <= lastDay), message('dateInvalid')),
  })
}

export type CollectionDateValues = z.infer<ReturnType<typeof collectionDateSchema>>

/** offer.error.*, because the field works like the one of an offer; tooMuch is orders.final.tooMuch */
export type FinalQuantityErrorKey =
  'quantityRequired' | 'quantityInvalid' | 'wholeNumber' | 'tooMuch' | 'notAccepted'

const quantityMessage = (key: FinalQuantityErrorKey) => ({ message: key })

type FinalQuantityLimits = {
  /** The quantity of the offer. More would need a new offer. */
  agreed: number
  /** Things that are counted, such as pieces, are whole numbers */
  counted: boolean
}

export function finalQuantitySchema({ agreed, counted }: FinalQuantityLimits) {
  /** A rule for a quantity that is a number; the others have their own message already */
  const amount = (fits: (value: number) => boolean) => (value: string) =>
    value === '' || !isQuantity(value) || fits(Number(value))
  return z.object({
    finalQuantity: z
      .string()
      .trim()
      .min(1, quantityMessage('quantityRequired'))
      .refine(isQuantity, quantityMessage('quantityInvalid'))
      .refine(
        amount((value) => !counted || Number.isInteger(value)),
        quantityMessage('wholeNumber'),
      )
      .refine(
        amount((value) => value <= agreed),
        quantityMessage('tooMuch'),
      ),
  })
}

export type FinalQuantityValues = z.infer<ReturnType<typeof finalQuantitySchema>>

/** As on the server */
export const CANCEL_REASON_MAX = 500

/** orders.cancel.error.* */
export type CancelOrderErrorKey = 'required' | 'tooLong' | 'notAccepted'

const reasonMessage = (key: CancelOrderErrorKey) => ({ message: key })

export const cancelOrderSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(1, reasonMessage('required'))
    .max(CANCEL_REASON_MAX, reasonMessage('tooLong')),
})

export type CancelOrderValues = z.infer<typeof cancelOrderSchema>
