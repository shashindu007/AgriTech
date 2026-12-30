// Form rules for a product (ATC-078). The server checks the same rules. Values are text, as the form
// fields give them. Each message is a key in products.json (errors.*).
import { z } from 'zod'
import { isQuantity } from '../../../lib/quantity'
import {
  STOCK_PROBLEM,
  stockFits,
  stockPriceFields,
  type StockPriceErrorKey,
} from './stockPriceSchema'

/** The same limits as on the server (SaveProductRequest) */
export const MAX_NAME = 120
export const MAX_BRAND = 80
export const MAX_DESCRIPTION = 2000

export type ProductErrorKey =
  | 'categoryRequired'
  | 'nameRequired'
  | 'tooLong'
  | 'descriptionRequired'
  | 'sizeRequired'
  | 'sizeInvalid'
  | 'wholePieces'
  | 'unitRequired'
  | StockPriceErrorKey

const message = (key: ProductErrorKey) => ({ message: key })

/** @param countUnits ids of the units that are counted, such as pieces */
export function productSchema(countUnits: readonly string[]) {
  return z
    .object({
      categoryId: z.string().min(1, message('categoryRequired')),
      name: z.string().trim().min(1, message('nameRequired')).max(MAX_NAME, message('tooLong')),
      brand: z.string().trim().max(MAX_BRAND, message('tooLong')),
      description: z
        .string()
        .trim()
        .min(1, message('descriptionRequired'))
        .max(MAX_DESCRIPTION, message('tooLong')),
      packageSize: z
        .string()
        .trim()
        .min(1, message('sizeRequired'))
        .refine(isQuantity, message('sizeInvalid')),
      packageUnitId: z.string().min(1, message('unitRequired')),
      ...stockPriceFields,
    })
    .refine(
      (product) =>
        !countUnits.includes(product.packageUnitId) ||
        !isQuantity(product.packageSize) ||
        Number.isInteger(Number(product.packageSize)),
      { ...message('wholePieces'), path: ['packageSize'] },
    )
    .refine(stockFits, STOCK_PROBLEM)
}

export type ProductFormValues = z.infer<ReturnType<typeof productSchema>>
