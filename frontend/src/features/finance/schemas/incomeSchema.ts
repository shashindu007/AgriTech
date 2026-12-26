// Form rules for income (ATC-027). The same rules as the server (RecordIncomeRequest). Each
// message is a key in finance.json (income.errors.*).
import { z } from 'zod'
import { todayInSriLanka } from '../../../lib/format'
import { isMoney } from '../../../lib/money'

export const INCOME_SOURCES = ['SALE', 'OTHER'] as const

export type IncomeErrorKey =
  | 'sourceRequired'
  | 'dateRequired'
  | 'dateInFuture'
  | 'amountRequired'
  | 'amountInvalid'
  | 'descriptionTooLong'

const message = (key: IncomeErrorKey) => ({ message: key })

export const incomeSchema = z.object({
  source: z
    .union([z.enum(INCOME_SOURCES), z.literal('')])
    .refine((source) => source !== '', message('sourceRequired')),
  incomeDate: z
    .string()
    .min(1, message('dateRequired'))
    .refine((date) => date <= todayInSriLanka(), message('dateInFuture')),
  amountLkr: z
    .string()
    .trim()
    .min(1, message('amountRequired'))
    .refine(isMoney, message('amountInvalid')),
  // "" means no crop, or the farmer does not know which
  cropCycleId: z.string(),
  description: z.string().trim().max(200, message('descriptionTooLong')),
})

/** What the form holds ('' before a type is chosen) and what it gives after the check. */
export type IncomeInput = z.input<typeof incomeSchema>
export type IncomeValues = z.output<typeof incomeSchema>
