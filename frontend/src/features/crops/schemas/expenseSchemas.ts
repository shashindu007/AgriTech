// Form rules for a farm cost (ATC-020): seeds, treatments, labour, machinery, transport and
// other costs, with a date, an amount in rupees and optional details.
import { z } from 'zod'
import { todayInSriLanka } from '../../../lib/format'
import { LIMITS, isMoney, message, optionalText, required } from './amounts'

export const EXPENSE_CATEGORIES = [
  'SEED',
  'FERTILIZER',
  'PESTICIDE',
  'LABOUR',
  'MACHINERY',
  'TRANSPORT',
  'WATER',
  'OTHER',
] as const

export const expenseSchema = z.object({
  category: z
    .union([z.enum(EXPENSE_CATEGORIES), z.literal('')])
    .refine((category) => category !== '', message('categoryRequired')),
  expenseDate: required('dateRequired').refine(
    (date) => date <= todayInSriLanka(),
    message('dateInFuture'),
  ),
  amountLkr: z
    .string()
    .trim()
    .min(1, message('amountRequired'))
    .refine(isMoney, message('amountInvalid')),
  description: optionalText(LIMITS.description, 'descriptionTooLong'),
})

/** What the form holds ('' before a type is chosen) and what it gives after the check. */
export type ExpenseInput = z.input<typeof expenseSchema>
export type ExpenseValues = z.output<typeof expenseSchema>
