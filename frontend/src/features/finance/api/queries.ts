// What the signed-in farmer's crops cost (ATC-026) and the money they received (ATC-027). The server adds the costs up from a
// database view each time, so the totals always match the saved costs.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { Period } from '../components/summaryPeriod'

export type CycleCosts = components['schemas']['CycleCostsResponse']
export type CategoryCost = components['schemas']['CategoryCost']

export type MoneySummary = components['schemas']['MoneySummaryResponse']
export type CropMoney = components['schemas']['CropMoney']

export type Income = components['schemas']['IncomeResponse']

export const financeKeys = {
  all: ['finance'] as const,
  cycles: ['finance', 'cycles'] as const,
  income: ['finance', 'income'] as const,
  summary: (period: Period, cropId?: number) =>
    ['finance', 'summary', period.from, period.to, cropId ?? null] as const,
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

/** The costs and income between two days, for all crops or one (ATC-030). */
export function useMoneySummary(period: Period, cropId: number | undefined, enabled: boolean) {
  const query = new URLSearchParams({ from: period.from, to: period.to })
  if (cropId !== undefined) query.set('cropCycleId', String(cropId))
  return useQuery({
    queryKey: financeKeys.summary(period, cropId),
    queryFn: ({ signal }) =>
      api.get<MoneySummary>(`/api/finance/summary?${query.toString()}`, signal),
    enabled,
  })
}
