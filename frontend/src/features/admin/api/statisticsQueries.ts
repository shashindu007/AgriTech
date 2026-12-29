// Reads the totals of the whole platform (ATC-096). Only administrators may read them (the server
// checks).
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Statistics = components['schemas']['StatisticsResponse']
export type StatisticsNow = components['schemas']['StatisticsNow']
export type StatisticsPeriod = components['schemas']['StatisticsPeriod']
export type DayCount = components['schemas']['DayCount']

/** The periods the server knows, in days with today */
export const PERIODS = [7, 30, 90] as const
export type PeriodDays = (typeof PERIODS)[number]

export function useStatistics(days: PeriodDays) {
  return useQuery({
    queryKey: ['admin', 'statistics', days],
    queryFn: ({ signal }) => api.get<Statistics>(`/api/admin/statistics?days=${days}`, signal),
    // The old numbers stay while another period loads, so the page does not jump
    placeholderData: keepPreviousData,
  })
}
