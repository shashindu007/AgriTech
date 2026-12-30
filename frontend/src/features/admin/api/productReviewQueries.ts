// The products of dealers that wait for a review (ATC-084). Only administrators may call these
// (the server checks).
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type ProductReviewItem = components['schemas']['ProductReviewItemResponse']
type ProductReviewPage = components['schemas']['ProductReviewPageResponse']

const PATH = '/api/admin/products'
const KEY = ['admin', 'products'] as const

export function useWaitingProducts(page: number) {
  return useQuery({
    queryKey: [...KEY, page],
    queryFn: ({ signal }) => api.get<ProductReviewPage>(`${PATH}?page=${page}`, signal),
    placeholderData: keepPreviousData,
  })
}

/** With the version the administrator saw, so the server refuses it after a change by the dealer */
export type ProductDecision =
  | { id: number; version: number; action: 'approve'; cropIds?: number[]; cropSource?: string }
  | { id: number; version: number; action: 'reject'; reason: string }

/** Approves or refuses. The list loads again, also after a refused decision. */
export function useDecideProduct() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: ({ id, action, ...body }: ProductDecision) =>
      api.post<void>(`${PATH}/${id}/${action}`, body),
    onSettled: () => client.invalidateQueries({ queryKey: KEY }),
  })
}
