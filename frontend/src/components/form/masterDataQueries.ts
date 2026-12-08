// Reads the active crops, districts and units for the shared drop-downs (ATC-098).
// Every signed-in user may read these. Deactivated rows are not sent, so new forms never offer them.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../api/client'
import type { components } from '../../api/generated/schema'

export type Crop = components['schemas']['CropResponse']
export type District = components['schemas']['DistrictResponse']
export type Unit = components['schemas']['UnitResponse']

/** Kept for 30 minutes: an administrator changes these lists rarely. */
const STALE_TIME = 30 * 60 * 1000

export const masterDataKeys = {
  all: ['master-data'] as const,
  crops: ['master-data', 'crops'] as const,
  districts: ['master-data', 'districts'] as const,
  units: ['master-data', 'units'] as const,
}

export function useActiveCrops() {
  return useQuery({
    queryKey: masterDataKeys.crops,
    queryFn: ({ signal }) => api.get<Crop[]>('/api/crops/crops', signal),
    staleTime: STALE_TIME,
  })
}

export function useActiveDistricts() {
  return useQuery({
    queryKey: masterDataKeys.districts,
    queryFn: ({ signal }) => api.get<District[]>('/api/shared/districts', signal),
    staleTime: STALE_TIME,
  })
}

export function useActiveUnits() {
  return useQuery({
    queryKey: masterDataKeys.units,
    queryFn: ({ signal }) => api.get<Unit[]>('/api/shared/units', signal),
    staleTime: STALE_TIME,
  })
}
