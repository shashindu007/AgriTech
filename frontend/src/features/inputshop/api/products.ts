// The signed-in dealer's own products and the permitted categories (ATC-078).
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Product = components['schemas']['ProductResponse']
export type ProductCategory = components['schemas']['ProductCategoryResponse']
export type ProductInput = components['schemas']['SaveProductRequest']

const MINE = ['inputshop', 'products', 'mine'] as const

export function useMyProducts() {
  return useQuery({
    queryKey: MINE,
    queryFn: ({ signal }) => api.get<Product[]>('/api/inputshop/products/mine', signal),
  })
}

/** The team changes this list only with a new version of the website. */
export function useProductCategories() {
  return useQuery({
    queryKey: ['inputshop', 'product-categories'],
    queryFn: ({ signal }) =>
      api.get<ProductCategory[]>('/api/inputshop/product-categories', signal),
    staleTime: Infinity,
  })
}

/**
 * Saves a product.
 * @param id the product to change, or undefined for a new one
 */
export function useSaveProduct(id: number | undefined) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (product: ProductInput) =>
      id === undefined
        ? api.post<Product>('/api/inputshop/products', product)
        : api.put<Product>(`/api/inputshop/products/${String(id)}`, product),
    // Also after an error: the product may have been changed on another phone
    onSettled: () => queryClient.invalidateQueries({ queryKey: MINE }),
  })
}
