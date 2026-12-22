// Form rules for a new listing (ATC-054) and a changed one (ATC-056). The server checks the same rules. Values are text, as
// the form fields give them. Each message is a key in marketplace.json (errors.*).
import { z } from 'zod'
import { isQuantity } from '../../../lib/quantity'

export type ListingErrorKey =
  | 'harvestRequired'
  | 'cropRequired'
  | 'quantityRequired'
  | 'quantityInvalid'
  | 'quantityTooBig'
  | 'wholeNumber'
  | 'alreadySold'
  | 'unitRequired'
  | 'dateRequired'
  | 'dateInPast'

const message = (key: ListingErrorKey) => ({ message: key })

const quantity = z
  .string()
  .trim()
  .min(1, message('quantityRequired'))
  .refine(isQuantity, message('quantityInvalid'))

/** Things that are counted, such as pieces, are whole numbers. */
const wholeIfCounted = (value: string, counted: boolean) =>
  !counted || !isQuantity(value) || Number.isInteger(Number(value))

/**
 * A listing from a recorded harvest. It has the unit of the harvest.
 * @param available what is left to list of each harvest, by its id
 * @param counted ids of the harvests that are counted, not weighed
 */
export function harvestListingSchema(
  available: ReadonlyMap<string, number>,
  counted: readonly string[],
) {
  return z
    .object({ harvestId: z.string().min(1, message('harvestRequired')), quantity })
    .refine(
      (listing) => Number(listing.quantity) <= (available.get(listing.harvestId) ?? Infinity),
      {
        ...message('quantityTooBig'),
        path: ['quantity'],
      },
    )
    .refine((listing) => wholeIfCounted(listing.quantity, counted.includes(listing.harvestId)), {
      ...message('wholeNumber'),
      path: ['quantity'],
    })
}

export type HarvestListingValues = z.infer<ReturnType<typeof harvestListingSchema>>

const dateFrom = (today: string) =>
  z
    .string()
    .min(1, message('dateRequired'))
    .refine((date) => date === '' || date >= today, message('dateInPast'))

/**
 * A listing of an expected harvest.
 * @param today today in Sri Lanka ("2026-12-22"); ISO dates sort as text in date order
 * @param countUnits ids of the units that are counted
 */
export function plannedListingSchema(today: string, countUnits: readonly string[]) {
  return z
    .object({
      cropCycleId: z.string().min(1, message('cropRequired')),
      quantity,
      unitId: z.string().min(1, message('unitRequired')),
      readyDate: dateFrom(today),
    })
    .refine((listing) => wholeIfCounted(listing.quantity, countUnits.includes(listing.unitId)), {
      ...message('wholeNumber'),
      path: ['quantity'],
    })
}

export type PlannedListingValues = z.infer<ReturnType<typeof plannedListingSchema>>

/**
 * What can be changed in a saved listing (ATC-056). The server checks what is left of the harvest.
 * @param today today in Sri Lanka for planned produce; null for a recorded harvest, which has no
 * ready date to change
 * @param counted whether the listing is counted, not weighed
 * @param sold what is already sold: the new quantity must be more (ATC-061)
 */
export function editListingSchema(today: string | null, counted: boolean, sold: number) {
  return z.object({
    quantity: quantity
      .refine((value) => wholeIfCounted(value, counted), message('wholeNumber'))
      .refine(
        (value) => sold === 0 || !isQuantity(value) || Number(value) > sold,
        message('alreadySold'),
      ),
    readyDate: today === null ? z.string() : dateFrom(today),
  })
}

export type EditListingValues = z.infer<ReturnType<typeof editListingSchema>>
