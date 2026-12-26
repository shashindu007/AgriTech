// What the signed-in farmer's crops cost (ATC-026). The server adds the costs up from a
// database view each time, so the totals always match the saved costs.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type CycleCosts = components['schemas']['CycleCostsResponse']
export type CategoryCost = components['schemas']['CategoryCost']

export const financeKeys = {
  cycles: ['finance', 'cycles'] as const,
}

/** Every crop with its total: growing ones first, then the newest planting. */
export function useCycleCosts() {
  return useQuery({
    queryKey: financeKeys.cycles,
    queryFn: ({ signal }) => api.get<CycleCosts[]>('/api/finance/cycles', signal),
  })
}
