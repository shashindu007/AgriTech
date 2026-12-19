// Form rules for a farm activity (ATC-018): watering, weeding, pruning, spraying, pest
// observations and other work, with a date and optional notes. Watering may have an amount.
import { z } from 'zod'
import { LIMITS, isQuantity, message, optionalText, required } from './amounts'

export const ACTIVITY_TYPES = [
  'WATERING',
  'WEEDING',
  'PRUNING',
  'SPRAYING',
  'FERTILIZING',
  'PEST_OBSERVATION',
  'OTHER',
] as const

export const activitySchema = z
  .object({
    activityType: z
      .union([z.enum(ACTIVITY_TYPES), z.literal('')])
      .refine((type) => type !== '', message('typeRequired')),
    activityDate: required('dateRequired'),
    waterAmount: z.string().trim().refine(isQuantity, message('quantityInvalid')),
    waterUnitId: z.string(),
    notes: optionalText(LIMITS.notes, 'notesTooLong'),
  })
  .refine((activity) => activity.waterAmount === '' || activity.waterUnitId !== '', {
    ...message('unitRequired'),
    path: ['waterUnitId'],
  })

export type ActivityValues = z.infer<typeof activitySchema>
