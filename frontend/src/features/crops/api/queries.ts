// Reads crop data for the crop record forms. Types come from the backend's OpenAPI description
// (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Variety = components['schemas']['VarietyResponse']
export type CropCycle = components['schemas']['CropCycleResponse']
/** A crop that is finished or whose plot was removed (ATC-025) */
export type PreviousCrop = components['schemas']['PreviousCropResponse']
export type StageChange = components['schemas']['StageChangeResponse']
export type FarmActivity = components['schemas']['FarmActivityResponse']
export type Expense = components['schemas']['ExpenseResponse']
export type Harvest = components['schemas']['HarvestResponse']
export type RecordPhoto = components['schemas']['RecordPhotoResponse']
export type QualityGrade = components['schemas']['QualityGradeResponse']
export type Plot = components['schemas']['PlotResponse']

/** Kept for 30 minutes, like the other master lists: an administrator changes them rarely. */
const STALE_TIME = 30 * 60 * 1000

export const cropKeys = {
  cycles: ['crops', 'crop-cycles'] as const,
  history: ['crops', 'crop-cycles', 'history'] as const,
  stageChanges: (cycleId: number) => ['crops', 'crop-cycles', cycleId, 'stage-changes'] as const,
  activities: (cycleId: number) => ['crops', 'crop-cycles', cycleId, 'activities'] as const,
  expenses: (cycleId: number) => ['crops', 'crop-cycles', cycleId, 'expenses'] as const,
  harvests: (cycleId: number) => ['crops', 'crop-cycles', cycleId, 'harvests'] as const,
  photos: (cycleId: number) => ['crops', 'crop-cycles', cycleId, 'photos'] as const,
  // The same key as the farms feature uses for this address, so a plot added on the My farm page
  // is offered here straight away. A feature may not import from another feature.
  plots: ['farms', 'plots'] as const,
  grades: (cropId: number) => ['crops', 'quality-grades', cropId] as const,
  varieties: (cropId: number) => ['crops', 'varieties', cropId] as const,
}

/** The active varieties of one crop (ATC-098). Nothing is asked until a crop is chosen. */
export function useVarieties(cropId: number | undefined) {
  return useQuery({
    queryKey: cropKeys.varieties(cropId ?? 0),
    queryFn: ({ signal }) =>
      api.get<Variety[]>(`/api/crops/crops/${String(cropId)}/varieties`, signal),
    select: (varieties) => varieties.filter((variety) => variety.active),
    enabled: cropId !== undefined,
    staleTime: STALE_TIME,
  })
}

/** My crop cycles (ATC-016): active ones first, then the latest planting date. */
export function useCropCycles() {
  return useQuery({
    queryKey: cropKeys.cycles,
    queryFn: ({ signal }) => api.get<CropCycle[]>('/api/crops/crop-cycles', signal),
    // Without internet it must fail with a message, not wait
    networkMode: 'always',
    refetchOnReconnect: true,
    // Removing a plot on the My farm page takes its crops away, and that feature cannot refresh this
    staleTime: 0,
  })
}

/** My previous crops (ATC-025), the latest planting date first. Kept fresh like the crops above. */
export function useCropHistory() {
  return useQuery({
    queryKey: cropKeys.history,
    queryFn: ({ signal }) => api.get<PreviousCrop[]>('/api/crops/crop-cycles/history', signal),
    networkMode: 'always',
    refetchOnReconnect: true,
    staleTime: 0,
  })
}

/** My plots in use, to choose where the crop is planted. */
export function useMyPlots() {
  return useQuery({
    queryKey: cropKeys.plots,
    queryFn: ({ signal }) => api.get<Plot[]>('/api/farms/plots', signal),
    // Without internet it must fail with a message, not wait
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/** The stages one of my crops went through, with their dates, the oldest first (ATC-017). */
export function useStageChanges(cycleId: number) {
  return useQuery({
    queryKey: cropKeys.stageChanges(cycleId),
    queryFn: ({ signal }) =>
      api.get<StageChange[]>(`/api/crops/crop-cycles/${String(cycleId)}/stage-changes`, signal),
  })
}

/** The work done for one of my crops, the latest first (ATC-018). */
export function useActivities(cycleId: number) {
  return useQuery({
    queryKey: cropKeys.activities(cycleId),
    queryFn: ({ signal }) =>
      api.get<FarmActivity[]>(`/api/crops/crop-cycles/${String(cycleId)}/activities`, signal),
  })
}

/** The costs of one of my crops, the latest first, also the ones of fertilizer records (ATC-020). */
export function useExpenses(cycleId: number) {
  return useQuery({
    queryKey: cropKeys.expenses(cycleId),
    queryFn: ({ signal }) =>
      api.get<Expense[]>(`/api/crops/crop-cycles/${String(cycleId)}/expenses`, signal),
  })
}

/** The actual harvests of one of my crops, the latest first (ATC-022). */
export function useHarvests(cycleId: number) {
  return useQuery({
    queryKey: cropKeys.harvests(cycleId),
    queryFn: ({ signal }) =>
      api.get<Harvest[]>(`/api/crops/crop-cycles/${String(cycleId)}/harvests`, signal),
  })
}

/** The photos of one of my crops, its work and its harvests, the oldest first (ATC-023). */
export function useRecordPhotos(cycleId: number) {
  return useQuery({
    queryKey: cropKeys.photos(cycleId),
    queryFn: ({ signal }) =>
      api.get<RecordPhoto[]>(`/api/crops/crop-cycles/${String(cycleId)}/photos`, signal),
  })
}

/** The quality grades a harvest of this crop can have (ATC-022). */
export function useQualityGrades(cropId: number) {
  return useQuery({
    queryKey: cropKeys.grades(cropId),
    queryFn: ({ signal }) =>
      api.get<QualityGrade[]>(`/api/crops/crops/${String(cropId)}/quality-grades`, signal),
    staleTime: STALE_TIME,
  })
}
