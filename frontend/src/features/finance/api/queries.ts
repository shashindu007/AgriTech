// What the signed-in farmer's crops cost (ATC-026) and the money they received (ATC-027). The server adds the costs up from a
// database view each time, so the totals always match the saved costs.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type CycleCosts = components['schemas']['CycleCostsResponse']
export type CategoryCost = components['schemas']['CategoryCost']

export type Income = components['schemas']['IncomeResponse']

export const financeKeys = {
  all: ['finance'] as const,
  cycles: ['finance', 'cycles'] as const,
  income: ['finance', 'income'] as const,
}

/** Every crop with its total: growing ones first, then the newest planting. */
export function useCycleCosts() {
  return useQuery({
    queryKey: financeKeys.cycles,
    queryFn: ({ signal }) => api.get<CycleCosts[]>('/api/finance/cycles', signal),
  })
}

/** All income, the latest first, also income that belongs to no crop. */
export function useIncome() {
  return useQuery({
    queryKey: financeKeys.income,
    queryFn: ({ signal }) => api.get<Income[]>('/api/finance/income', signal),
  })
}
