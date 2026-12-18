// Reads reference prices (ATC-047) and the price filter lists (ATC-048) from the server.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type PriceList = components['schemas']['PriceListResponse']
export type MarketPrice = components['schemas']['MarketPriceResponse']
export type PriceFilterOptions = components['schemas']['PriceFilterOptionsResponse']
export type PriceType = NonNullable<MarketPrice['priceType']>

/**
 * What the user wants to see. A filter that is not chosen is left out (undefined).
 * Dates are calendar days like "2026-11-01", as the server expects.
 */
export type PriceFilters = {
  cropId?: number
  marketId?: number
  priceType?: PriceType
  from?: string
  to?: string
}

/** Rows per page. The server allows 1 to 100. */
export const PAGE_SIZE = 20

export const referencePriceKeys = {
  all: ['prices', 'reference'] as const,
  // The filters are part of the key, so each filter has its own cached list
  page: (page: number, filters: PriceFilters = {}) =>
    [...referencePriceKeys.all, { page, size: PAGE_SIZE, ...filters }] as const,
  filterOptions: ['prices', 'filter-options'] as const,
}

/** The list address with only the filters the user chose, for example "?page=0&size=20&cropId=3". */
export function priceListPath(page: number, filters: PriceFilters = {}): string {
  const params = new URLSearchParams({ page: String(page), size: String(PAGE_SIZE) })
  for (const [name, value] of Object.entries(filters)) {
    if (value !== undefined) {
      params.set(name, String(value))
    }
  }
  return `/api/prices/market-prices?${params.toString()}`
}

export function fetchReferencePrices(
  page: number,
  filters: PriceFilters = {},
  signal?: AbortSignal,
): Promise<PriceList> {
  return api.get<PriceList>(priceListPath(page, filters), signal)
}

/**
 * One page of the reference prices that match the filters, newest report first. While the
 * next page or filter loads, the current list stays on screen (keepPreviousData) so it does
 * not jump or flash empty. {@code enabled: false} asks nothing, for example while the dates
 * are the wrong way round.
 */
export function useReferencePrices(page: number, filters: PriceFilters = {}, enabled = true) {
  return useQuery({
    queryKey: referencePriceKeys.page(page, filters),
    queryFn: ({ signal }) => fetchReferencePrices(page, filters, signal),
    placeholderData: keepPreviousData,
    enabled,
  })
}

/**
 * The crops and markets that have prices, for the filter lists. They change only when an
 * administrator adds a report, so they are kept for 5 minutes before asking again.
 */
export function usePriceFilterOptions() {
  return useQuery({
    queryKey: referencePriceKeys.filterOptions,
    queryFn: ({ signal }) =>
      api.get<PriceFilterOptions>('/api/prices/market-prices/filter-options', signal),
    staleTime: 5 * 60 * 1000,
  })
}

export type PriceFormOptions = components['schemas']['PriceFormOptionsResponse']

export const adminPriceKeys = {
  formOptions: ['prices', 'admin', 'form-options'] as const,
}

/**
 * Every source, crop, market and unit for the admin price form (ATC-051), also those without
 * prices yet. Admins only: anyone else gets 403.
 */
export function usePriceFormOptions() {
  return useQuery({
    queryKey: adminPriceKeys.formOptions,
    queryFn: ({ signal }) => api.get<PriceFormOptions>('/api/admin/prices/form-options', signal),
    staleTime: 5 * 60 * 1000,
  })
}
