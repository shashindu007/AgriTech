// Form rules for the admin price page (ATC-051). The same rules as the server, so most mistakes
// are shown before anything is sent. Each message is a key in prices.json (admin.errors.*), so
// the form shows it in the admin's language.
import { z } from 'zod'
import { PRICE_TYPES } from '../hooks/usePriceFilters'

/** Largest file the server takes (1 MB). */
export const MAX_FILE_BYTES = 1024 * 1024

/** Rupees with up to 2 decimals, for example 350 or 350.50. Same rule as the server. */
const PRICE_PATTERN = /^\d+(\.\d{1,2})?$/

/** The largest price numeric(12,2) holds: 10 digits before the point. */
const MAX_PRICE = 9_999_999_999.99

export type ErrorKey =
  | 'sourceRequired'
  | 'dateRequired'
  | 'dateFuture'
  | 'fileRequired'
  | 'fileNotCsv'
  | 'fileTooBig'
  | 'fileEmpty'
  | 'cropRequired'
  | 'marketRequired'
  | 'priceTypeRequired'
  | 'unitRequired'
  | 'priceFormat'
  | 'priceAboveZero'
  | 'priceTooLarge'
  | 'priceNeeded'
  | 'minAboveMax'
  | 'averageOutsideRange'
  | 'serverInvalid'
  | 'reasonRequired'
  | 'reasonTooLong'
  | 'nothingChanged'

const message = (key: ErrorKey) => ({ message: key })

/** The report date: needed, and not after today in Sri Lanka (the server checks the same). */
function reportDate(today: string) {
  return z
    .string()
    .min(1, message('dateRequired'))
    .refine((date) => date <= today, message('dateFuture'))
}

/** The fields of the upload form. The file input gives a FileList. */
export function priceUploadSchema(today: string) {
  return z.object({
    sourceCode: z.string().min(1, message('sourceRequired')),
    reportDate: reportDate(today),
    file: z
      .custom<FileList>(
        (files) => files instanceof FileList && files.length === 1,
        message('fileRequired'),
      )
      .refine((files) => files[0].name.toLowerCase().endsWith('.csv'), message('fileNotCsv'))
      .refine((files) => files[0].size > 0, message('fileEmpty'))
      .refine((files) => files[0].size <= MAX_FILE_BYTES, message('fileTooBig')),
  })
}

export type PriceUploadValues = z.infer<ReturnType<typeof priceUploadSchema>>

/** One price field: empty, or rupees above 0 with up to 2 decimals. */
const price = z
  .string()
  .trim()
  .refine((value) => value === '' || PRICE_PATTERN.test(value), message('priceFormat'))
  .refine(
    (value) => value === '' || !PRICE_PATTERN.test(value) || Number(value) > 0,
    message('priceAboveZero'),
  )
  .refine((value) => value === '' || Number(value) <= MAX_PRICE, message('priceTooLarge'))

/** The empty price is null: the server keeps it as "not given". */
export function priceValue(text: string): number | null {
  return text.trim() === '' ? null : Number(text)
}

/** At least one price, lowest not above highest, average in between. Same as the server. */
function checkPricesFit(
  values: { priceMin: string; priceMax: string; priceAvg: string },
  context: z.RefinementCtx,
) {
  const min = priceValue(values.priceMin)
  const max = priceValue(values.priceMax)
  const avg = priceValue(values.priceAvg)
  if (min === null && max === null && avg === null) {
    context.addIssue({ code: 'custom', path: ['priceAvg'], ...message('priceNeeded') })
    return
  }
  if (min !== null && max !== null && min > max) {
    context.addIssue({ code: 'custom', path: ['priceMin'], ...message('minAboveMax') })
    return
  }
  if (avg !== null && ((min !== null && avg < min) || (max !== null && avg > max))) {
    context.addIssue({ code: 'custom', path: ['priceAvg'], ...message('averageOutsideRange') })
  }
}

/** The fields of the one-price form. Names are sent, as in a price file. */
export function priceEntrySchema(today: string) {
  return z
    .object({
      sourceCode: z.string().min(1, message('sourceRequired')),
      reportDate: reportDate(today),
      crop: z.string().min(1, message('cropRequired')),
      variety: z.string(),
      market: z.string().min(1, message('marketRequired')),
      // A string, because the drop-down starts empty ('') before a type is chosen
      priceType: z
        .string()
        .refine(
          (type) => (PRICE_TYPES as readonly string[]).includes(type),
          message('priceTypeRequired'),
        ),
      unit: z.string().min(1, message('unitRequired')),
      priceMin: price,
      priceMax: price,
      priceAvg: price,
    })
    .superRefine((values, context) => checkPricesFit(values, context))
}

export type PriceEntryValues = z.input<ReturnType<typeof priceEntrySchema>>

/** Longest reason the server keeps. */
export const MAX_REASON_LENGTH = 300

/** The fields of a correction: the unit, the three prices and why. */
export function priceCorrectionSchema() {
  return z
    .object({
      unit: z.string().min(1, message('unitRequired')),
      priceMin: price,
      priceMax: price,
      priceAvg: price,
      reason: z
        .string()
        .trim()
        .min(1, message('reasonRequired'))
        .max(MAX_REASON_LENGTH, message('reasonTooLong')),
    })
    .superRefine((values, context) => checkPricesFit(values, context))
}

export type PriceCorrectionFormValues = z.input<ReturnType<typeof priceCorrectionSchema>>
