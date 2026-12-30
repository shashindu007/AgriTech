import { useSearchParams } from 'react-router'
import { readPage } from '../../../lib/addressValues'
import type { OrderStatus } from '../api/queries'

/** In the order in which a sale goes through them */
export const ORDER_STATUSES: readonly OrderStatus[] = [
  'OFFER_ACCEPTED',
  'AWAITING_CONFIRMATION',
  'READY_FOR_COLLECTION',
  'COMPLETED',
  'CANCELLED',
]

/**
 * What the My orders page shows (ATC-070), kept in the page address, for example
 * /market/orders?status=COMPLETED&page=2, so a reload and the back button show the same orders.
 */
export function useOrdersAddress() {
  const [params, setParams] = useSearchParams()
  const status = ORDER_STATUSES.find((each) => each === params.get('status'))

  const show = (nextStatus: OrderStatus | undefined, page: number) =>
    setParams({
      ...(nextStatus && { status: nextStatus }),
      ...(page > 0 && { page: String(page + 1) }),
    })

  return {
    /** Undefined for all orders */
    status,
    page: readPage(params.get('page')),
    /** Another status starts at its first page */
    setStatus: (next: OrderStatus | undefined) => show(next, 0),
    setPage: (page: number) => show(status, page),
  }
}
