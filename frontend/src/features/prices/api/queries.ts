// Reads reference prices from the server (ATC-047). Types come from the backend's OpenAPI
// description (npm run generate:api), never written by hand.
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type PriceList = components['schemas']['PriceListResponse']
export type MarketPrice = components['schemas']['MarketPriceResponse']

/** Rows per page. The server allows 1 to 100. */
export const PAGE_SIZE = 20

export const referencePriceKeys = {
  all: ['prices', 'reference'] as const,
  page: (page: number) => [...referencePriceKeys.all, { page, size: PAGE_SIZE }] as const,
}

export function fetchReferencePrices(page: number, signal?: AbortSignal): Promise<PriceList> {
  return api.get<PriceList>(`/api/prices/market-prices?page=${page}&size=${PAGE_SIZE}`, signal)
}

/**
 * One page of reference prices, newest report first. While the next page loads, the current
 * page stays on screen (keepPreviousData) so the list does not jump or flash empty.
 */
export function useReferencePrices(page: number) {
  return useQuery({
    queryKey: referencePriceKeys.page(page),
    queryFn: ({ signal }) => fetchReferencePrices(page, signal),
    placeholderData: keepPreviousData,
  })
}
