// Changes to the signed-in farmer's crop cycles (ATC-016, ATC-017).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { CropCycleValues } from '../schemas/cropCycleSchemas'
import { cropKeys, type CropCycle } from './queries'

type NewCropCycle = components['schemas']['CreateCropCycleRequest']
type ChangeStage = components['schemas']['ChangeStageRequest']
type CropCyclePlan = components['schemas']['UpdateCropCycleRequest']

/** The form's texts as the server wants them: numbers, and null for what was left empty. */
function toPlan(values: CropCycleValues): CropCyclePlan {
  const hasQuantity = values.plannedQuantity !== ''
  return {
    varietyId: values.varietyId ? Number(values.varietyId) : null,
    season: values.season || null,
    plantingDate: values.plantingDate,
    expectedHarvestDate: values.expectedHarvestDate,
    plannedQuantity: hasQuantity ? Number(values.plannedQuantity) : null,
    plannedUnitId: hasQuantity ? Number(values.plannedUnitId) : null,
    notes: values.notes || null,
  }
}

/**
 * Saves a new crop cycle, or the changed plan of the one with this id. The plot and crop of a
 * saved cycle never change, so they are sent only for a new one.
 */
export function useSaveCropCycle(id?: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: CropCycleValues) =>
      id === undefined
        ? api.post<CropCycle>('/api/crops/crop-cycles', {
            plotId: Number(values.plotId),
            cropId: Number(values.cropId),
            ...toPlan(values),
          } satisfies NewCropCycle)
        : api.put<CropCycle>(`/api/crops/crop-cycles/${String(id)}`, toPlan(values)),
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}

/** Moves a crop to another stage. The server saves the date; COMPLETED finishes the crop. */
export function useChangeStage(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (change: ChangeStage) =>
      api.post<CropCycle>(`/api/crops/crop-cycles/${String(id)}/stage`, change),
    // The key of the list is the start of the stage history's key, so both load again
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}
