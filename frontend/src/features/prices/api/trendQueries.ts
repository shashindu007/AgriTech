// Reads the price history for the trend chart (ATC-049). Types come from the backend's OpenAPI
// description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { PriceFilters, PriceType } from './queries'

export type PriceTrend = components['schemas']['PriceTrendResponse']
export type PriceTrendSeries = components['schemas']['PriceTrendSeries']
export type PriceTrendPoint = components['schemas']['PriceTrendPoint']

/** A trend is one crop at one market for one price type, so prices are never mixed. */
export type TrendChoice = {
  cropId: number
  marketId: number
  priceType: PriceType
  from?: string
  to?: string
}

/**
 * The trend for the chosen filters, or undefined until a crop, a market and a price type are
 * all chosen. The dates are the same as the list's.
 */
export function trendChoice({
  cropId,
  marketId,
  priceType,
  from,
  to,
}: PriceFilters): TrendChoice | undefined {
  if (cropId === undefined || marketId === undefined || priceType === undefined) {
    return undefined
  }
  return { cropId, marketId, priceType, from, to }
}

/** The trend address with only the values that are set. */
export function priceTrendPath(choice: TrendChoice): string {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(choice)) {
    if (value !== undefined) {
      params.set(name, String(value))
    }
  }
  return `/api/prices/market-prices/trend?${params.toString()}`
}

export const priceTrendKeys = {
  // Under ['prices'], so refreshing all price data after an upload (ATC-051) refreshes this too
  trend: (choice: TrendChoice | undefined) => ['prices', 'trend', choice ?? null] as const,
}

/**
 * The price history for the chart. Nothing is asked until a crop, market and price type are
 * chosen, or while {@code enabled} is false (dates the wrong way round). Prices change only
 * when an administrator adds a report, so the answer is kept for 5 minutes.
 */
export function usePriceTrend(choice: TrendChoice | undefined, enabled = true) {
  return useQuery({
    queryKey: priceTrendKeys.trend(choice),
    queryFn: ({ signal }) => api.get<PriceTrend>(priceTrendPath(choice as TrendChoice), signal),
    enabled: enabled && choice !== undefined,
    staleTime: 5 * 60 * 1000,
  })
}
