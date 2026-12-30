// The orders and enquiries a farmer sent to dealers (ATC-082). The server shows each farmer only their own.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { SUPPLIES_KEY } from './supplies'

export type PlaceOrder = components['schemas']['PlaceOrderRequest']
export type PlacedOrder = components['schemas']['PlacedOrderResponse']
export type PlacedOrders = components['schemas']['PlacedOrdersResponse']
export type SupplyOrderKind = NonNullable<PlaceOrder['kind']>

const PATH = '/api/inputshop/orders'
const KEY = ['inputshop', 'placedOrders'] as const
const LISTS = [...KEY, 'list'] as const

/** The dealer can change the status at any time, so nothing old is shown without asking again */
const ALWAYS_NEW = { staleTime: 0, networkMode: 'always', refetchOnReconnect: true } as const

/** @param page the page number, from 0 */
export function usePlacedOrders(page: number) {
  return useQuery({
    queryKey: [...LISTS, page],
    queryFn: ({ signal }) => api.get<PlacedOrders>(`${PATH}/mine?page=${String(page)}`, signal),
    placeholderData: (previous) => previous,
    ...ALWAYS_NEW,
  })
}

/** @param id undefined when the page address has no valid ID: then nothing is asked */
export function usePlacedOrder(id: number | undefined) {
  return useQuery({
    queryKey: [...KEY, 'one', id],
    queryFn: ({ signal }) => api.get<PlacedOrder>(`${PATH}/mine/${String(id)}`, signal),
    enabled: id !== undefined,
    ...ALWAYS_NEW,
  })
}

/** Sends an order or enquiry. The dealer is told, so it must not go out later. */
export function usePlaceOrder() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: PlaceOrder) => api.post<PlacedOrder>(PATH, request),
    networkMode: 'always',
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: LISTS }),
    onError: (error) => {
      // The price, the stock or the product itself is not as on the screen any more
      if (error instanceof ApiError && (error.status === 409 || error.status === 404)) {
        void queryClient.invalidateQueries({ queryKey: SUPPLIES_KEY })
      }
    },
  })
}
