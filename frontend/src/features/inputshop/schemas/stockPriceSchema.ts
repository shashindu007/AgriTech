// Form rules for the price and stock of a product (ATC-078, ATC-079). The server checks the same rules.
// Each message is a key in products.json (errors.*).
import { z } from 'zod'
import { isMoney } from '../../../lib/money'

/** The same limit as on the server (SaveProductRequest) */
const MAX_STOCK = 1_000_000

export const STOCK_STATUSES = ['IN_STOCK', 'LOW', 'OUT'] as const

export type StockPriceErrorKey = 'priceRequired' | 'priceInvalid' | 'stockInvalid'

const message = (key: StockPriceErrorKey) => ({ message: key })

const isStock = (value: string) =>
  /^\d{1,7}$/.test(value) && Number(value) > 0 && Number(value) <= MAX_STOCK

export const stockPriceFields = {
  priceLkr: z
    .string()
    .trim()
    .min(1, message('priceRequired'))
    .refine(isMoney, message('priceInvalid')),
  stockStatus: z.enum(STOCK_STATUSES),
  stockQty: z.string().trim(),
}

type Stock = { stockStatus: (typeof STOCK_STATUSES)[number]; stockQty: string }

/** Out of stock needs no number: it always means 0 packages. */
export const stockFits = (stock: Stock) => stock.stockStatus === 'OUT' || isStock(stock.stockQty)

export const STOCK_PROBLEM = { ...message('stockInvalid'), path: ['stockQty'] }

/** What the server gets: the number of packages for this stock status. */
export const packagesOf = (stock: Stock) =>
  stock.stockStatus === 'OUT' ? 0 : Number(stock.stockQty)

export const stockPriceSchema = z.object(stockPriceFields).refine(stockFits, STOCK_PROBLEM)

export type StockPriceValues = z.infer<typeof stockPriceSchema>
