// Weather alerts for the farmer's own crops (ATC-034). The server compares the forecast with the
// crops every hour (docs/weather.md); the website only shows the result.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type WeatherAlert = components['schemas']['WeatherAlertResponse']
type DismissAlerts = components['schemas']['DismissWeatherAlertsRequest']

const alertsKey = ['weather', 'alerts'] as const

/** An open page asks again this often */
const REFRESH_EVERY = 5 * 60 * 1000

/**
 * My alerts from today on. Without internet the request must fail, not wait: a farmer must never
 * take "not loaded" for "no alerts".
 */
export function useWeatherAlerts() {
  return useQuery({
    queryKey: alertsKey,
    queryFn: ({ signal }) => api.get<WeatherAlert[]>('/api/weather/alerts', signal),
    // A notification may be newer than the list we have (ATC-038)
    staleTime: 0,
    networkMode: 'always',
    refetchOnReconnect: true,
    refetchInterval: REFRESH_EVERY,
  })
}

/** Hides one card. A card can stand for several crops, so it sends all its alerts. */
export function useDismissAlert() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (alertIds: number[]) =>
      api.post<void>('/api/weather/alerts/dismiss', { alertIds } satisfies DismissAlerts),
    networkMode: 'always',
    // Also after an error: the alert may be gone already, for example with an archived plot
    onSettled: () => queryClient.invalidateQueries({ queryKey: alertsKey }),
  })
}
