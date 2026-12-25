// Form rules for an offer (ATC-063). The server checks the same rules. Values are text, as the form
// fields give them. Each message is a key in marketplace.json (offer.error.*).
import { z } from 'zod'
import { daysAfter } from '../../../lib/format'
import { isMoney, MAX_MONEY, totalOf } from '../../../lib/money'
import { isQuantity } from '../../../lib/quantity'

/** An offer stays open for this many days after today at most, as on the server. */
export const OFFER_MAX_DAYS = 30
export const OFFER_NOTES_MAX = 500

export type OfferErrorKey =
  | 'priceRequired'
  | 'priceInvalid'
  | 'quantityRequired'
  | 'quantityInvalid'
  | 'wholeNumber'
  | 'tooMuch'
  | 'tooLittle'
  | 'totalInvalid'
  | 'dateRequired'
  | 'dateInvalid'
  | 'notesTooLong'
  | 'agreeRequired'
  | 'notAccepted'

const message = (key: OfferErrorKey) => ({ message: key })

/** The total in rupees, or null while the price or the quantity is empty or wrong. */
export function offerTotal(price: string, quantity: string): number | null {
  const [rupees, amount] = [price.trim(), quantity.trim()]
  if (!rupees || !amount || !isMoney(rupees) || !isQuantity(amount)) return null
  return totalOf(Number(rupees), Number(amount))
}

type OfferLimits = {
  /** Today in Sri Lanka ("2026-12-24"); ISO dates sort as text in date order */
  today: string
  available: number
  /** The smallest quantity of the listing, when it has one */
  minimum?: number | null
  /** Things that are counted, such as pieces, are whole numbers */
  counted: boolean
}

export function offerSchema({ today, available, minimum, counted }: OfferLimits) {
  const lastDay = daysAfter(today, OFFER_MAX_DAYS)
  /** A rule for a quantity that is a number; the others have their own message already */
  const amount = (fits: (value: number) => boolean) => (value: string) =>
    !isQuantity(value) || value === '' || fits(Number(value))
  return z
    .object({
      pricePerUnit: z
        .string()
        .trim()
        .min(1, message('priceRequired'))
        .refine(isMoney, message('priceInvalid')),
      quantity: z
        .string()
        .trim()
        .min(1, message('quantityRequired'))
        .refine(isQuantity, message('quantityInvalid'))
        .refine(
          amount((value) => !counted || Number.isInteger(value)),
          message('wholeNumber'),
        )
        .refine(
          amount((value) => value <= available),
          message('tooMuch'),
        )
        .refine(
          amount((value) => value >= (minimum ?? 0)),
          message('tooLittle'),
        ),
      lastDay: z
        .string()
        .min(1, message('dateRequired'))
        .refine(
          (date) => date === '' || (date >= today && date <= lastDay),
          message('dateInvalid'),
        ),
      notes: z.string().trim().max(OFFER_NOTES_MAX, message('notesTooLong')),
      agree: z.boolean().refine((ticked) => ticked, message('agreeRequired')),
    })
    .refine(
      ({ pricePerUnit, quantity }) => {
        const total = offerTotal(pricePerUnit, quantity)
        return total === null || (total > 0 && total <= MAX_MONEY)
      },
      { ...message('totalInvalid'), path: ['pricePerUnit'] },
    )
}

export type OfferValues = z.infer<ReturnType<typeof offerSchema>>
