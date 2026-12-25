// Form rule for the collection date of an order (ATC-070). The server checks the same. Each message
// is a key in marketplace.json (orders.error.*).
import { z } from 'zod'
import { daysAfter } from '../../../lib/format'

/** The collection is at most this many days from today, as on the server. */
export const COLLECTION_MAX_DAYS = 365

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
