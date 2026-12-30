// The search of farm supplies (ATC-080) and one product of it (ATC-081). Farmers and administrators may call it (the server checks).
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { SupplyFilters } from '../hooks/useSupplyAddress'

export type Supply = components['schemas']['FoundProductResponse']
export type SupplyFilterOptions = components['schemas']['ProductFilterOptionsResponse']
export type SupplyChoice = components['schemas']['ProductChoice']
export type SupplyDetails = components['schemas']['ProductDetailsResponse']
type SupplySearch = components['schemas']['ProductSearchResponse']

const PATH = '/api/inputshop/products'
/** Every search and product that is on screen or kept */
export const SUPPLIES_KEY = ['inputshop', 'supplies'] as const

/** Links to photos work for 10 minutes, so an open page asks again before that. */
const NEW_PHOTO_LINKS_MS = 8 * 60 * 1000

/**
 * One page of the supplies that match every filter. While the next page loads, the current one stays
 * on screen. A new filter starts empty, so old results never look like the answer to it. Without
 * internet it must fail with a message, not wait.
 *
 * @param page the page number, from 0
 */
export function useSupplySearch(filters: SupplyFilters, page: number) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([name, value]) => params.set(name, String(value)))
  const question = params.toString()
  params.set('page', String(page))
  return useQuery({
    queryKey: [...SUPPLIES_KEY, 'search', question, page],
    queryFn: ({ signal }) => api.get<SupplySearch>(`${PATH}?${params.toString()}`, signal),
    placeholderData: (previous, previousQuery) =>
      previousQuery?.queryKey[3] === question ? previous : undefined,
    refetchInterval: NEW_PHOTO_LINKS_MS,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * One product with all its photos and the shop.
 * @param id undefined when the page address has no valid ID: then nothing is asked
 */
export function useSupply(id: number | undefined) {
  return useQuery({
    queryKey: [...SUPPLIES_KEY, 'one', id],
    queryFn: ({ signal }) => api.get<SupplyDetails>(`${PATH}/${String(id)}`, signal),
    enabled: id !== undefined,
    refetchInterval: NEW_PHOTO_LINKS_MS,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/** The categories, crops and districts that have a product now, for the filters. */
export function useSupplyFilterOptions() {
  return useQuery({
    queryKey: [...SUPPLIES_KEY, 'filter-options'],
    queryFn: ({ signal }) => api.get<SupplyFilterOptions>(`${PATH}/filter-options`, signal),
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}
