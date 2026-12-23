// Reads the weather forecast (ATC-032), which our server gets from Open-Meteo, and the official
// warnings (ATC-035), which an administrator enters.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Forecast = components['schemas']['ForecastResponse']
export type ForecastDay = components['schemas']['ForecastDay']
export type WeatherWarning = components['schemas']['WeatherWarningResponse']
export type AdminWeatherWarning = components['schemas']['AdminWeatherWarningResponse']
export type AdminWeatherWarningList = components['schemas']['AdminWeatherWarningListResponse']
export type WarningSeverity = NonNullable<WeatherWarning['severity']>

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

export const warningKeys = {
  all: ['weather', 'warnings'] as const,
  district: (districtId: number) => ['weather', 'warnings', 'active', { districtId }] as const,
  admin: (page: number) => ['weather', 'warnings', 'admin', { page }] as const,
}

/** A new warning must reach an open page soon, so ask again every 5 minutes. */
const WARNINGS_EVERY = 5 * 60 * 1000

/**
 * The official warnings that cover a district now, most severe first.
 *
 * Also asks when the phone is offline. By default the query would wait without an error, and an old
 * "no warnings" would stay on the page. Now it fails, and the page says so.
 */
export function useWarnings(districtId: number) {
  return useQuery({
    queryKey: warningKeys.district(districtId),
    queryFn: ({ signal }) =>
      api.get<WeatherWarning[]>(`/api/weather/warnings?districtId=${districtId}`, signal),
    staleTime: 0,
    refetchInterval: WARNINGS_EVERY,
    networkMode: 'always',
    // 'always' turns this off, but the warnings must come back as soon as the internet does
    refetchOnReconnect: true,
  })
}

export const ADMIN_WARNINGS_PATH = '/api/admin/weather/warnings'

/** One page of all warnings, also the ones that are over. For administrators. */
export function useAdminWarnings(page: number) {
  return useQuery({
    queryKey: warningKeys.admin(page),
    queryFn: ({ signal }) =>
      api.get<AdminWeatherWarningList>(`${ADMIN_WARNINGS_PATH}?page=${page}`, signal),
    placeholderData: keepPreviousData,
  })
}
