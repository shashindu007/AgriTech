// The shop of an agro-dealer: the dealer's own, and one as farmers see it (ATC-077).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type MyShop = components['schemas']['MyShopResponse']
export type DealerShop = components['schemas']['DealerShopResponse']
export type Business = components['schemas']['BusinessResponse']
export type ShopDetails = components['schemas']['ShopDetails']

const MINE = '/api/inputshop/dealer-profile'
const KEY = ['inputshop', 'shop'] as const

export function useMyShop() {
  return useQuery({
    queryKey: [...KEY, 'mine'],
    queryFn: ({ signal }) => api.get<MyShop>(MINE, signal),
  })
}

export function useSaveShop() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (details: ShopDetails) => api.put<MyShop>(MINE, details),
    onSuccess: (shop) => {
      queryClient.setQueryData([...KEY, 'mine'], shop)
      // The page that farmers see shows the new details
      void queryClient.invalidateQueries({ queryKey: [...KEY, 'dealer'] })
    },
    networkMode: 'always',
  })
}

/** null = there is no shop to show; the server does not say why */
export function useDealerShop(dealerId: string) {
  return useQuery({
    queryKey: [...KEY, 'dealer', dealerId],
    queryFn: async ({ signal }) => {
      try {
        return await api.get<DealerShop>(
          `/api/inputshop/dealers/${encodeURIComponent(dealerId)}`,
          signal,
        )
      } catch (error) {
        // 400: the address of the page has no number in it
        if (error instanceof ApiError && (error.status === 404 || error.status === 400)) return null
        throw error
      }
    },
  })
}
