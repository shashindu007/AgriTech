// Form rules for a crop cycle (ATC-016) and a stage change (ATC-017). The server checks the
// same rules (crops CropCycleRules). Values are text, as the form fields give them.
import { z } from 'zod'
import type { CropCycle } from '../api/queries'
import { isQuantity } from '../../../lib/quantity'
import { LIMITS, message, optionalText, required } from './amounts'

export const SEASONS = ['YALA', 'MAHA', 'OTHER'] as const

export const STAGES = [
  'LAND_PREP',
  'PLANTING',
  'GROWING',
  'FLOWERING',
  'HARVESTING',
  'COMPLETED',
] as const

export const cropCycleSchema = z
  .object({
    plotId: required('plotRequired'),
    cropId: required('cropRequired'),
    varietyId: z.string(),
    season: z.union([z.enum(SEASONS), z.literal('')]),
    plantingDate: required('plantingDateRequired'),
    expectedHarvestDate: required('harvestDateRequired'),
    plannedQuantity: z.string().trim().refine(isQuantity, message('quantityInvalid')),
    plannedUnitId: z.string(),
    notes: optionalText(LIMITS.notes, 'notesTooLong'),
  })
  // ISO dates ("2026-12-19") sort as text in date order
  .refine(
    (cycle) =>
      cycle.plantingDate === '' ||
      cycle.expectedHarvestDate === '' ||
      cycle.expectedHarvestDate >= cycle.plantingDate,
    { ...message('harvestBeforePlanting'), path: ['expectedHarvestDate'] },
  )
  .refine((cycle) => cycle.plannedQuantity === '' || cycle.plannedUnitId !== '', {
    ...message('unitRequired'),
    path: ['plannedUnitId'],
  })

export type CropCycleValues = z.infer<typeof cropCycleSchema>

export const emptyCropCycle: CropCycleValues = {
  plotId: '',
  cropId: '',
  varietyId: '',
  season: '',
  plantingDate: '',
  expectedHarvestDate: '',
  plannedQuantity: '',
  plannedUnitId: '',
  notes: '',
}

const text = (value: string | number | null | undefined) => (value == null ? '' : String(value))

/** A saved cycle as the form fields hold it. */
export function valuesOf(cycle: CropCycle): CropCycleValues {
  return {
    plotId: text(cycle.plotId),
    cropId: text(cycle.cropId),
    varietyId: text(cycle.varietyId),
    season: cycle.season ?? '',
    plantingDate: text(cycle.plantingDate),
    expectedHarvestDate: text(cycle.expectedHarvestDate),
    plannedQuantity: text(cycle.plannedQuantity),
    plannedUnitId: text(cycle.plannedUnitId),
    notes: text(cycle.notes),
  }
}

/** Moving a crop to another stage. The server saves the date of each change (ATC-017). */
export const stageChangeSchema = z.object({
  stage: z
    .union([z.enum(STAGES), z.literal('')])
    .refine((stage) => stage !== '', message('stageRequired')),
})

/** What the form holds ('' before a choice) and what it gives after the check (a real stage). */
export type StageChangeInput = z.input<typeof stageChangeSchema>
export type StageChangeValues = z.output<typeof stageChangeSchema>
