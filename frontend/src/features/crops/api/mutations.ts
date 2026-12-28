// Changes to the signed-in farmer's crop cycles and the records of a crop (ATC-016 to ATC-023).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import { deleteFile } from '../../../api/files'
import type { components } from '../../../api/generated/schema'
import type { ActivityValues } from '../schemas/activitySchemas'
import type { CropCycleValues } from '../schemas/cropCycleSchemas'
import type { ExpenseValues } from '../schemas/expenseSchemas'
import type { FertilizerValues } from '../schemas/fertilizerSchemas'
import type { HarvestValues } from '../schemas/harvestSchemas'
import {
  cropKeys,
  type CropCycle,
  type Expense,
  type FarmActivity,
  type Harvest,
  type RecordPhoto,
} from './queries'

type NewCropCycle = components['schemas']['CreateCropCycleRequest']
type ChangeStage = components['schemas']['ChangeStageRequest']
type NewActivity = components['schemas']['RecordActivityRequest']
type NewFertilizerUse = components['schemas']['RecordFertilizerRequest']
type NewExpense = components['schemas']['RecordExpenseRequest']
type NewHarvest = components['schemas']['RecordHarvestRequest']
type NewPhoto = components['schemas']['AddPhotoRequest']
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

/** Saves work done for a crop. Only watering can have an amount, so others send none. */
export function useRecordActivity(cycleId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: ActivityValues) => {
      const hasWater = values.activityType === 'WATERING' && values.waterAmount !== ''
      return api.post<FarmActivity>(`/api/crops/crop-cycles/${String(cycleId)}/activities`, {
        activityType: values.activityType,
        activityDate: values.activityDate,
        waterAmount: hasWater ? Number(values.waterAmount) : null,
        waterUnitId: hasWater ? Number(values.waterUnitId) : null,
        notes: values.notes || null,
      } satisfies NewActivity)
    },
    // Also the crop itself: it may have been finished on another phone
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}

/** Saves used fertilizer. The server saves its cost, when given, with the crop's costs. */
export function useRecordFertilizer(cycleId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: FertilizerValues) =>
      api.post<FarmActivity>(`/api/crops/crop-cycles/${String(cycleId)}/fertilizer-uses`, {
        productName: values.productName,
        quantity: Number(values.quantity),
        unitId: Number(values.unitId),
        applicationDate: values.applicationDate,
        costLkr: values.costLkr === '' ? null : Number(values.costLkr),
      } satisfies NewFertilizerUse),
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}

/** Saves money spent on a crop. */
export function useRecordExpense(cycleId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: ExpenseValues) =>
      api.post<Expense>(`/api/crops/crop-cycles/${String(cycleId)}/expenses`, {
        category: values.category,
        expenseDate: values.expenseDate,
        amountLkr: Number(values.amountLkr),
        description: values.description || null,
      } satisfies NewExpense),
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}

/** Saves what was really harvested from a crop. */
export function useRecordHarvest(cycleId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: HarvestValues) =>
      api.post<Harvest>(`/api/crops/crop-cycles/${String(cycleId)}/harvests`, {
        harvestDate: values.harvestDate,
        quantity: Number(values.quantity),
        unitId: Number(values.unitId),
        gradeId: values.gradeId ? Number(values.gradeId) : null,
        lossQuantity: values.lossQuantity ? Number(values.lossQuantity) : null,
        lossReason: values.lossReason || null,
        notes: values.notes || null,
      } satisfies NewHarvest),
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}

/** Puts an uploaded photo on a crop, or on one piece of work or harvest of it (ATC-023). */
export function useAddPhoto(cycleId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (photo: NewPhoto) =>
      api.post<RecordPhoto>(`/api/crops/crop-cycles/${String(cycleId)}/photos`, photo),
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}

/** Takes a photo off a record and deletes the file. */
export function useRemovePhoto(cycleId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async ({ id, fileId }: RecordPhoto) => {
      await api.delete(`/api/crops/crop-cycles/${String(cycleId)}/photos/${String(id)}`)
      // Nobody needs the file now. If this fails, it only stays private on the server.
      if (fileId !== undefined) await deleteFile(fileId).catch(() => undefined)
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: cropKeys.cycles }),
  })
}
