// Reads the weather forecast (ATC-032), which our server gets from Open-Meteo, and the official
// warnings (ATC-035), which an administrator enters.
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { keepPreviousData, useQuery, skipToken } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { LatLng } from '../../../components/map/mapSettings'

export type Forecast = components['schemas']['ForecastResponse']
export type ForecastDay = components['schemas']['ForecastDay']
export type Plot = components['schemas']['PlotResponse']
export type Farm = components['schemas']['FarmResponse']
export type WeatherWarning = components['schemas']['WeatherWarningResponse']
export type AdminWeatherWarning = components['schemas']['AdminWeatherWarningResponse']
export type AdminWeatherWarningList = components['schemas']['AdminWeatherWarningListResponse']
export type WarningSeverity = NonNullable<WeatherWarning['severity']>

/** What the user wants the weather of (ATC-031) */
export type WeatherPlace =
  { kind: 'district'; id: number } | { kind: 'plot'; id: number } | { kind: 'map'; point: LatLng }

export const forecastKeys = {
  place: (place: WeatherPlace | undefined) => ['weather', 'forecast', place] as const,
}

/** The server keeps a forecast for hours, so asking again within 10 minutes brings nothing new. */
const STALE_TIME = 10 * 60 * 1000

/** While an old forecast is shown, ask again this often: the server also waits 1 minute. */
const RETRY_OLD_AFTER = 60 * 1000

/** Our server counts map places per hour, so an open page asks for them less often. */
const RETRY_OLD_MAP_AFTER = 5 * 60 * 1000

function loadForecast(place: WeatherPlace, signal: AbortSignal) {
  switch (place.kind) {
    case 'district':
      return api.get<Forecast>(`/api/weather/forecast?districtId=${place.id}`, signal)
    case 'plot':
      return api.get<Forecast>(`/api/weather/forecast/plots/${place.id}`, signal)
    case 'map':
      // In the body: an address is kept in logs, and this may be somebody's field
      return api.post<Forecast>('/api/weather/forecast/map-point', {
        latitude: place.point.lat,
        longitude: place.point.lng,
      })
  }
}

/** The forecast of a place. Asks nothing until one is chosen. */
export function useForecast(place: WeatherPlace | undefined) {
  return useQuery({
    queryKey: forecastKeys.place(place),
    queryFn: place ? ({ signal }) => loadForecast(place, signal) : skipToken,
    // The farmer may just have put the plot on the map, so a plot is always asked again
    staleTime: place?.kind === 'plot' ? 0 : STALE_TIME,
    refetchInterval: (query) => {
      if (!query.state.data?.stale) return false
      return place?.kind === 'map' ? RETRY_OLD_MAP_AFTER : RETRY_OLD_AFTER
    },
  })
}

/**
 * My plots, to choose the weather of one. The same keys as in the farms feature, so a new plot on
 * the My farm page shows here too. Only farmers have plots.
 */
export function useMyPlots(isFarmer: boolean) {
  return useQuery({
    queryKey: ['farms', 'plots'],
    queryFn: ({ signal }) => api.get<Plot[]>('/api/farms/plots', signal),
    enabled: isFarmer,
  })
}

/** My farms: their names, and the district for the official warnings. */
export function useMyFarms(isFarmer: boolean) {
  return useQuery({
    queryKey: ['farms', 'farms'],
    queryFn: ({ signal }) => api.get<Farm[]>('/api/farms/farms', signal),
    enabled: isFarmer,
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
