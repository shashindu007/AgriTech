// Changes to official warnings by an administrator (ATC-035): add, correct, end. The server
// records who, when and why.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { ADMIN_WARNINGS_PATH, warningKeys, type AdminWeatherWarning } from './queries'

export type NewWarning = components['schemas']['CreateWeatherWarningRequest']
export type CorrectedWarning = components['schemas']['CorrectWeatherWarningRequest']

/**
 * A change shows at once in the admin list and on the weather page. A refused correction or end loads
 * the list again too, because somebody else may have changed the warning.
 */
function useRefreshWarnings() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: warningKeys.all })
}

export function useAddWarning() {
  const refresh = useRefreshWarnings()
  return useMutation({
    mutationFn: (warning: NewWarning) =>
      api.post<AdminWeatherWarning>(ADMIN_WARNINGS_PATH, warning),
    onSuccess: () => refresh(),
  })
}

export function useCorrectWarning(id: number) {
  const refresh = useRefreshWarnings()
  return useMutation({
    mutationFn: (warning: CorrectedWarning) =>
      api.put<AdminWeatherWarning>(`${ADMIN_WARNINGS_PATH}/${id}`, warning),
    onSettled: () => refresh(),
  })
}

export function useEndWarning(id: number) {
  const refresh = useRefreshWarnings()
  return useMutation({
    mutationFn: (reason: string) =>
      api.post<AdminWeatherWarning>(`${ADMIN_WARNINGS_PATH}/${id}/end`, { reason }),
    onSettled: () => refresh(),
  })
}
