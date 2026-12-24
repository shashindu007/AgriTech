// Reads whether the price and weather data is fresh, and which imports had problems (ATC-094).
// Only administrators may read this (the server checks).
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type LatestPriceImport = components['schemas']['LatestPriceImportResponse']
export type ImportProblem = components['schemas']['PriceImportProblemResponse']
export type ImportProblemList = components['schemas']['PriceImportProblemListResponse']
export type DistrictForecastStatus = components['schemas']['DistrictForecastStatusResponse']

const IMPORTS = '/api/admin/prices/imports'

/** The newest report of every price source */
export function useLatestPriceImports() {
  return useQuery({
    queryKey: ['admin', 'data-status', 'prices'],
    queryFn: ({ signal }) => api.get<LatestPriceImport[]>(`${IMPORTS}/latest`, signal),
  })
}

/** One page of the imports that did not save every row, newest first */
export function useImportProblems(page: number) {
  return useQuery({
    queryKey: ['admin', 'data-status', 'problems', { page }],
    queryFn: ({ signal }) => api.get<ImportProblemList>(`${IMPORTS}?page=${page}`, signal),
    placeholderData: keepPreviousData,
  })
}

/** The last forecast update of every district */
export function useForecastStatus() {
  return useQuery({
    queryKey: ['admin', 'data-status', 'weather'],
    queryFn: ({ signal }) => api.get<DistrictForecastStatus[]>('/api/admin/weather/status', signal),
  })
}
