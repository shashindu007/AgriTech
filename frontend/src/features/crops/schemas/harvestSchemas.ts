// Form rules for an actual harvest (ATC-022). The server checks the same rules (crops
// HarvestRules). Values are text, as the form fields give them. The expected harvest is part of
// the crop form (cropCycleSchemas).
import { z } from 'zod'
import { isQuantity } from '../../../lib/quantity'
import { LIMITS, message, optionalText, required } from './amounts'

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
