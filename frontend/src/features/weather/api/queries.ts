// Reads the weather forecast (ATC-032) from our server, which asks Open-Meteo.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Forecast = components['schemas']['ForecastResponse']
export type ForecastDay = components['schemas']['ForecastDay']

export const forecastKeys = {
  district: (districtId: number | undefined) => ['weather', 'forecast', { districtId }] as const,
}

/** The server keeps a forecast for hours, so asking again within 10 minutes brings nothing new. */
const STALE_TIME = 10 * 60 * 1000

/** While an old forecast is shown, ask again this often: the server also waits 1 minute. */
const RETRY_OLD_AFTER = 60 * 1000

/** The forecast of a district's main town. Asks nothing until a district is chosen. */
export function useForecast(districtId: number | undefined) {
  return useQuery({
    queryKey: forecastKeys.district(districtId),
    queryFn: ({ signal }) =>
      api.get<Forecast>(`/api/weather/forecast?districtId=${districtId}`, signal),
    enabled: districtId !== undefined,
    staleTime: STALE_TIME,
    refetchInterval: (query) => (query.state.data?.stale ? RETRY_OLD_AFTER : false),
  })
}
