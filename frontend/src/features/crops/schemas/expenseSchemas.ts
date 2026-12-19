// Form rules for a farm cost (ATC-020): seeds, treatments, labour, machinery, transport and
// other costs, with a date, an amount in rupees and optional details.
import { z } from 'zod'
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
  expenseDate: required('dateRequired'),
  amountLkr: z
    .string()
    .trim()
    .min(1, message('amountRequired'))
    .refine(isMoney, message('amountInvalid')),
  description: optionalText(LIMITS.description, 'descriptionTooLong'),
})

export type ExpenseValues = z.infer<typeof expenseSchema>
