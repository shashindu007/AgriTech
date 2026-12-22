// Form rules for a new listing (ATC-054). The server checks the same rules. Values are text, as
// the form fields give them. Each message is a key in marketplace.json (errors.*).
import { z } from 'zod'
import { isQuantity } from '../../../lib/quantity'

export type ListingErrorKey =
  | 'harvestRequired'
  | 'cropRequired'
  | 'quantityRequired'
  | 'quantityInvalid'
  | 'quantityTooBig'
  | 'unitRequired'
  | 'dateRequired'
  | 'dateInPast'

const message = (key: ListingErrorKey) => ({ message: key })

const quantity = z
  .string()
  .trim()
  .min(1, message('quantityRequired'))
  .refine(isQuantity, message('quantityInvalid'))

/**
 * A listing from a recorded harvest. It has the unit of the harvest.
 * @param available what is left to list of each harvest, by its id
 */
export function harvestListingSchema(available: ReadonlyMap<string, number>) {
  return z
    .object({ harvestId: z.string().min(1, message('harvestRequired')), quantity })
    .refine(
      (listing) => Number(listing.quantity) <= (available.get(listing.harvestId) ?? Infinity),
      {
        ...message('quantityTooBig'),
        path: ['quantity'],
      },
    )
}

export type HarvestListingValues = z.infer<ReturnType<typeof harvestListingSchema>>

/**
 * A listing of an expected harvest.
 * @param today today in Sri Lanka ("2026-12-22"); ISO dates sort as text in date order
 */
export function plannedListingSchema(today: string) {
  return z.object({
    cropCycleId: z.string().min(1, message('cropRequired')),
    quantity,
    unitId: z.string().min(1, message('unitRequired')),
    readyDate: z
      .string()
      .min(1, message('dateRequired'))
      .refine((date) => date === '' || date >= today, message('dateInPast')),
  })
}

export type PlannedListingValues = z.infer<ReturnType<typeof plannedListingSchema>>
