import { useSearchParams } from 'react-router'
import { readPage } from '../../../lib/addressValues'

/** In the order of the buttons */
export const OFFER_STATUSES = ['PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'WITHDRAWN'] as const
export type OfferStatus = (typeof OFFER_STATUSES)[number]

/**
 * What the My offers page shows (ATC-073), kept in the page address, for example
 * /market/offers?status=EXPIRED&page=2, so a reload and the back button show the same offers.
 */
export function useOffersAddress() {
  const [params, setParams] = useSearchParams()
  const status = OFFER_STATUSES.find((each) => each === params.get('status')) ?? 'PENDING'

  const show = (nextStatus: OfferStatus, page: number) =>
    setParams({
      ...(nextStatus !== 'PENDING' && { status: nextStatus }),
      ...(page > 0 && { page: String(page + 1) }),
    })

  return {
    status,
    page: readPage(params.get('page')),
    /** Another status starts at its first page */
    setStatus: (next: OfferStatus) => show(next, 0),
    setPage: (page: number) => show(status, page),
  }
}
