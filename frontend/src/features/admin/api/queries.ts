// Reads the master lists for the administrator's list manager (ATC-098).
// These answers include deactivated rows. Only administrators may read them (the server checks).
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Crop = components['schemas']['CropResponse']
export type Variety = components['schemas']['VarietyResponse']
export type District = components['schemas']['DistrictResponse']
export type Unit = components['schemas']['UnitResponse']
export type CropCategory = NonNullable<Crop['category']>
export type SaveCropRequest = components['schemas']['SaveCropRequest']
export type SaveVarietyRequest = components['schemas']['SaveVarietyRequest']
export type UpdateListNamesRequest = components['schemas']['UpdateListNamesRequest']

/** Every crop category, in the order the form offers them. */
export const CROP_CATEGORIES: CropCategory[] = [
  'VEGETABLE',
  'FRUIT',
  'GRAIN',
  'PULSE',
  'SPICE',
  'OTHER',
]

export const BASE = '/api/admin/master-lists'

export const masterListKeys = {
  all: ['admin', 'master-lists'] as const,
  crops: ['admin', 'master-lists', 'crops'] as const,
  varieties: (cropId: number) => ['admin', 'master-lists', 'varieties', cropId] as const,
  districts: ['admin', 'master-lists', 'districts'] as const,
  units: ['admin', 'master-lists', 'units'] as const,
}

export function useAdminCrops() {
  return useQuery({
    queryKey: masterListKeys.crops,
    queryFn: ({ signal }) => api.get<Crop[]>(`${BASE}/crops`, signal),
  })
}

export function useAdminVarieties(cropId: number) {
  return useQuery({
    queryKey: masterListKeys.varieties(cropId),
    queryFn: ({ signal }) => api.get<Variety[]>(`${BASE}/crops/${cropId}/varieties`, signal),
  })
}

export function useAdminDistricts() {
  return useQuery({
    queryKey: masterListKeys.districts,
    queryFn: ({ signal }) => api.get<District[]>(`${BASE}/districts`, signal),
  })
}

export function useAdminUnits() {
  return useQuery({
    queryKey: masterListKeys.units,
    queryFn: ({ signal }) => api.get<Unit[]>(`${BASE}/units`, signal),
  })
}
