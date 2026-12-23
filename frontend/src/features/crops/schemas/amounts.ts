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

/** Largest values that fit the database: 9 digits before the point for quantities, 10 for money. */
const MAX_QUANTITY = 999_999_999.999
const MAX_MONEY = 9_999_999_999.99

const QUANTITY = /^\d+(\.\d{1,3})?$/
const MONEY = /^\d+(\.\d{1,2})?$/

function fits(value: string, pattern: RegExp, max: number) {
  return pattern.test(value) && Number(value) > 0 && Number(value) <= max
}

/** "" (left empty) or a quantity above 0 with at most 3 decimals. */
export function isQuantity(value: string) {
  return value === '' || fits(value, QUANTITY, MAX_QUANTITY)
}

/** "" (left empty) or rupees above 0 with at most 2 decimals (cents). */
export function isMoney(value: string) {
  return value === '' || fits(value, MONEY, MAX_MONEY)
}

/** A text field that may be left empty, up to a limit. */
export const optionalText = (max: number, tooLong: CropErrorKey) =>
  z.string().trim().max(max, message(tooLong))

/** A drop-down or date that must be filled ("" means nothing chosen). */
export const required = (key: CropErrorKey) => z.string().min(1, message(key))
