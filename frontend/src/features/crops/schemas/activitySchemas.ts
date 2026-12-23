// Form rules for a farm activity (ATC-018): watering, weeding, pruning, spraying, pest
// observations and other work, with a date and optional notes. Watering may have an amount.
import { z } from 'zod'
import { todayInSriLanka } from '../../../lib/format'
import { isQuantity } from '../../../lib/quantity'
import { LIMITS, message, optionalText, required } from './amounts'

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
    // Work that was done, so not later than today. ISO dates sort as text in date order
    activityDate: required('dateRequired').refine(
      (date) => date <= todayInSriLanka(),
      message('dateInFuture'),
    ),
    waterAmount: z.string().trim().refine(isQuantity, message('quantityInvalid')),
    waterUnitId: z.string(),
    notes: optionalText(LIMITS.notes, 'notesTooLong'),
  })
  .refine((activity) => activity.waterAmount === '' || activity.waterUnitId !== '', {
    ...message('unitRequired'),
    path: ['waterUnitId'],
  })

/** What the form holds ('' before a type is chosen) and what it gives after the check. */
export type ActivityInput = z.input<typeof activitySchema>
export type ActivityValues = z.output<typeof activitySchema>
