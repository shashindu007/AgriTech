// Shared checks for the crop record forms (ATC-016 to ATC-020). The same rules as the server
// (crops Amounts and CropCycleRules) and the database types: quantities are numeric(12,3) and
// money is numeric(12,2) in rupees. Each message is a key in crops.json (errors.*).
import { z } from 'zod'

export type CropErrorKey =
  | 'plotRequired'
  | 'cropRequired'
  | 'stageRequired'
  | 'typeRequired'
  | 'categoryRequired'
  | 'dateRequired'
  | 'dateInFuture'
  | 'plantingDateRequired'
  | 'harvestDateRequired'
  | 'harvestBeforePlanting'
  | 'harvestDateFuture'
  | 'quantityRequired'
  | 'quantityInvalid'
  | 'wholeNumber'
  | 'unitRequired'
  | 'amountRequired'
  | 'amountInvalid'
  | 'productRequired'
  | 'productTooLong'
  | 'descriptionTooLong'
  | 'notesTooLong'
  | 'lossTooBig'
  | 'lossReasonTooLong'

export const message = (key: CropErrorKey) => ({ message: key })

/** Text limits. The server takes the same ones when its API is added. */
export const LIMITS = { notes: 2000, product: 100, description: 200, lossReason: 200 }

/** The largest amount that fits the database: 10 digits before the point */
const MAX_MONEY = 9_999_999_999.99

const MONEY = /^\d+(\.\d{1,2})?$/

/** "" (left empty) or rupees above 0 with at most 2 decimals (cents). */
export function isMoney(value: string) {
  return value === '' || (MONEY.test(value) && Number(value) > 0 && Number(value) <= MAX_MONEY)
}

/** A text field that may be left empty, up to a limit. */
export const optionalText = (max: number, tooLong: CropErrorKey) =>
  z.string().trim().max(max, message(tooLong))

/** A drop-down or date that must be filled ("" means nothing chosen). */
export const required = (key: CropErrorKey) => z.string().min(1, message(key))
