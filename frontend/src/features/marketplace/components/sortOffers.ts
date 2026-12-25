import type { ReceivedOffer } from '../api/queries'

export const OFFER_SORTS = ['TOTAL', 'PRICE', 'QUANTITY', 'ENDS'] as const
export type OfferSort = (typeof OFFER_SORTS)[number]

const byNumber = (a: number | undefined, b: number | undefined) => (a ?? 0) - (b ?? 0)

const compare: Record<OfferSort, (a: ReceivedOffer, b: ReceivedOffer) => number> = {
  TOTAL: (a, b) => byNumber(b.totalValue, a.totalValue),
  PRICE: (a, b) => byNumber(b.pricePerUnit, a.pricePerUnit),
  QUANTITY: (a, b) => byNumber(b.quantity, a.quantity),
  ENDS: (a, b) => Date.parse(a.expiresAt ?? '') - Date.parse(b.expiresAt ?? ''),
}

/** The offers in the order the farmer chose (ATC-065). Of two equal ones, the older one is first. */
export function sortOffers(offers: ReceivedOffer[], sort: OfferSort): ReceivedOffer[] {
  return offers.toSorted((a, b) => compare[sort](a, b) || byNumber(a.number, b.number))
}
