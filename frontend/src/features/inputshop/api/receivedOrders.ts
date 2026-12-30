// The orders and enquiries a dealer received (ATC-083). The server shows each dealer only their own.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type ReceivedOrders = components['schemas']['ReceivedOrdersResponse']
export type ReceivedOrder = components['schemas']['ReceivedOrderResponse']
export type ReceivedOrderDetails = components['schemas']['ReceivedOrderDetailsResponse']
export type ChangeOrderStatus = components['schemas']['ChangeOrderStatusRequest']
export type InputOrderStatus = NonNullable<ReceivedOrder['status']>

/** In the order in which an order goes through them */
export const INPUT_ORDER_STATUSES: readonly InputOrderStatus[] = [
  'NEW',
  'CONFIRMED',
  'READY',
  'COMPLETED',
  'CANCELLED',
]

const PATH = '/api/inputshop/orders/received'
const KEY = ['inputshop', 'receivedOrders'] as const
const LISTS = [...KEY, 'list'] as const
const one = (id: number | undefined) => [...KEY, 'one', id] as const

/** A new order can come at any time, so nothing old is shown without asking again */
const ALWAYS_NEW = { staleTime: 0, networkMode: 'always', refetchOnReconnect: true } as const

/**
 * @param status undefined for all of them
 * @param page the page number, from 0
 */
export function useReceivedOrders(status: InputOrderStatus | undefined, page: number) {
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) })
  return useQuery({
    queryKey: [...LISTS, status, page],
    queryFn: ({ signal }) => api.get<ReceivedOrders>(`${PATH}?${params.toString()}`, signal),
    placeholderData: (previous) => previous,
    ...ALWAYS_NEW,
  })
}

/** @param id undefined when the page address has no valid ID: then nothing is asked */
export function useReceivedOrder(id: number | undefined) {
  return useQuery({
    queryKey: one(id),
    queryFn: ({ signal }) => api.get<ReceivedOrderDetails>(`${PATH}/${String(id)}`, signal),
    enabled: id !== undefined,
    ...ALWAYS_NEW,
  })
}

/** Takes the next step. The farmer is told, so it must not go out later. */
export function useChangeOrderStatus(orderId: number) {
  const queryClient = useQueryClient()
  const queryKey = one(orderId)
  return useMutation({
    mutationFn: (change: ChangeOrderStatus) =>
      api.post<ReceivedOrderDetails>(`${PATH}/${String(orderId)}/status`, change),
    networkMode: 'always',
    onSuccess: async (details) => {
      // An older answer that is still on its way must not replace the new status
      await queryClient.cancelQueries({ queryKey })
      queryClient.setQueryData(queryKey, details)
      void queryClient.invalidateQueries({ queryKey: LISTS })
    },
    onError: () => void queryClient.invalidateQueries({ queryKey: KEY }),
  })
}
