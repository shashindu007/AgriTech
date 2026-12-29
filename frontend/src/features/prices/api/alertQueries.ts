// Reads the signed-in farmer's price alerts (ATC-052).
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type PriceAlert = components['schemas']['PriceAlertResponse']
export type AlertDirection = NonNullable<PriceAlert['direction']>

export const priceAlertKeys = {
  all: ['prices', 'alerts'] as const,
}

/**
 * My price alerts: the active ones, then the ones that were reached last. Without internet the
 * request must fail, not wait, so the farmer sees a message instead of "Loading" for ever.
 */
export function usePriceAlerts() {
  return useQuery({
    queryKey: priceAlertKeys.all,
    queryFn: ({ signal }) => api.get<PriceAlert[]>('/api/prices/alerts', signal),
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}
