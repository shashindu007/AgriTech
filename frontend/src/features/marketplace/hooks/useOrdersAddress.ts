import { useStatusAddress } from '../../../lib/useStatusAddress'
import type { OrderStatus } from '../api/queries'

/** In the order in which a sale goes through them */
export const ORDER_STATUSES: readonly OrderStatus[] = [
  'OFFER_ACCEPTED',
  'AWAITING_CONFIRMATION',
  'READY_FOR_COLLECTION',
  'COMPLETED',
  'CANCELLED',
]

/** What the My orders page shows (ATC-070), kept in the page address. */
export const useOrdersAddress = () => useStatusAddress(ORDER_STATUSES)
