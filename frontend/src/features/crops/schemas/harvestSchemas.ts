// Form rules for the expected harvest (ATC-021) and an actual harvest (ATC-022). The server
// checks the same rules (crops CropCycleRules and HarvestRules). Values are text, as the form
// fields give them.
import { z } from 'zod'
import { LIMITS, isQuantity, message, optionalText, required } from './amounts'

/**
 * The expected harvest of a crop cycle (ATC-021): its planned quantity and unit. It is a plan,
 * never shown as an actual harvest. Leaving both empty removes the plan.
 */
export const expectedHarvestSchema = z
  .object({
    plannedQuantity: z.string().trim().refine(isQuantity, message('quantityInvalid')),
    plannedUnitId: z.string(),
  })
  .refine((plan) => plan.plannedQuantity === '' || plan.plannedUnitId !== '', {
    ...message('unitRequired'),
    path: ['plannedUnitId'],
  })

export type ExpectedHarvestValues = z.infer<typeof expectedHarvestSchema>

type HarvestSchemaOptions = {
  /** The planting date of the crop cycle ("2026-09-01"): a harvest cannot be earlier */
  plantingDate: string
  /** Today in Sri Lanka ("2026-12-21"): an actual harvest cannot be later */
  today: string
}

/**
 * An actual harvest (ATC-022): date, quantity, unit, optional grade and an optional loss that
 * is not more than the quantity. ISO dates ("2026-12-21") sort as text in date order.
 */
export function harvestSchema({ plantingDate, today }: HarvestSchemaOptions) {
  return z
    .object({
      harvestDate: required('dateRequired')
        .refine((date) => date === '' || date >= plantingDate, message('harvestBeforePlanting'))
        .refine((date) => date === '' || date <= today, message('harvestDateFuture')),
      quantity: z
        .string()
        .trim()
        .min(1, message('quantityRequired'))
        .refine(isQuantity, message('quantityInvalid')),
      unitId: required('unitRequired'),
      gradeId: z.string(),
      lossQuantity: z.string().trim().refine(isQuantity, message('quantityInvalid')),
      lossReason: optionalText(LIMITS.lossReason, 'lossReasonTooLong'),
      notes: optionalText(LIMITS.notes, 'notesTooLong'),
    })
    .refine(
      // Only when both are valid numbers; otherwise their own message is shown
      (harvest) =>
        harvest.lossQuantity === '' ||
        harvest.quantity === '' ||
        !isQuantity(harvest.lossQuantity) ||
        !isQuantity(harvest.quantity) ||
        Number(harvest.lossQuantity) <= Number(harvest.quantity),
      { ...message('lossTooBig'), path: ['lossQuantity'] },
    )
}

export type HarvestValues = z.infer<ReturnType<typeof harvestSchema>>

export const emptyHarvest: HarvestValues = {
  harvestDate: '',
  quantity: '',
  unitId: '',
  gradeId: '',
  lossQuantity: '',
  lossReason: '',
  notes: '',
}
