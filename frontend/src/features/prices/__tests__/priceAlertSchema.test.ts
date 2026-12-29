import { describe, expect, it } from 'vitest'
import type { MarketPrice } from '../api/queries'
import { latestPrice, reaches } from '../components/comparePrices'
import {
  newPriceAlert,
  priceAlertSchema,
  valuesOf,
  type PriceAlertValues,
} from '../schemas/priceAlertSchema'

const values: PriceAlertValues = {
  cropId: '3',
  priceType: 'WHOLESALE',
  marketId: '',
  unitId: '1',
  direction: 'AT_OR_ABOVE',
  price: '350',
}

/** The mistakes as "field: message". */
function mistakes(changed: Partial<PriceAlertValues>, saved = false) {
  const { error } = priceAlertSchema(saved).safeParse({ ...values, ...changed })
  return (error?.issues ?? []).map(({ path, message }) => `${path.join('.')}: ${message}`)
}

describe('priceAlertSchema (ATC-052)', () => {
  it('accepts any market, but needs a crop, price type and unit', () => {
    expect(mistakes({})).toEqual([])
    expect(mistakes({ cropId: '', priceType: '', unitId: '' })).toEqual([
      'cropId: cropRequired',
      'priceType: priceTypeRequired',
      'unitId: unitRequired',
    ])
  })

  it('needs only a price for a saved alert', () => {
    expect(mistakes({ cropId: '', priceType: '', unitId: '' }, true)).toEqual([])
    expect(mistakes({ price: '' }, true)).toEqual(['price: priceRequired'])
  })

  it.each(['0', '-5', '350.505', '1,250', 'Rs 350', '99999999999'])(
    'refuses the price %s',
    (price) => expect(mistakes({ price })).toEqual(['price: priceInvalid']),
  )

  it('takes a price with spaces around it', () => {
    expect(priceAlertSchema(false).parse({ ...values, price: ' 350.50 ' }).price).toBe('350.50')
  })
})

describe('the first values of the form', () => {
  const lists = {
    crops: [{ id: 3 }],
    markets: [{ id: 2, name: 'Test Market A' }],
    units: [
      { id: 7, code: 'PIECE' },
      { id: 1, code: 'KG' },
    ],
  }

  it('takes only choices that are in the lists, per kilogram', () => {
    expect(newPriceAlert({ cropId: 3, marketId: 2, priceType: 'RETAIL' }, lists)).toMatchObject({
      cropId: '3',
      marketId: '2',
      priceType: 'RETAIL',
      unitId: '1',
    })
    expect(newPriceAlert({ cropId: 9, marketId: 9 }, { ...lists, units: [] })).toMatchObject({
      cropId: '',
      marketId: '',
      priceType: '',
      unitId: '',
    })
  })

  it('has the target of a saved alert', () => {
    expect(valuesOf({ direction: 'AT_OR_BELOW', targetPriceLkr: 120.5 })).toMatchObject({
      direction: 'AT_OR_BELOW',
      price: '120.5',
    })
  })
})

describe('latestPrice', () => {
  const report = (id: number, changed: Partial<MarketPrice>): MarketPrice => ({
    id,
    unit: { code: 'KG' },
    reportDate: '2026-10-14',
    ...changed,
  })
  const idOf = (...args: Parameters<typeof latestPrice>) => latestPrice(...args)?.price.id

  it('is the best price of the newest report in this unit', () => {
    const prices = [
      report(1, { priceAvgLkr: 9, unit: { code: 'PIECE' }, reportDate: '2026-10-15' }),
      report(2, { priceAvgLkr: 380 }),
      report(3, { priceAvgLkr: 360 }),
      report(4, { priceAvgLkr: 400, reportDate: '2026-10-13' }),
    ]
    expect(idOf(prices, 'KG', 'AT_OR_ABOVE')).toBe(2)
    expect(idOf(prices, 'KG', 'AT_OR_BELOW')).toBe(3)
    expect(idOf(prices, 'L', 'AT_OR_ABOVE')).toBeUndefined()
  })

  it('compares the price that is sure when there is no average, like the server', () => {
    const range = [report(1, { priceMinLkr: 280, priceMaxLkr: 300 })]
    expect(latestPrice(range, 'KG', 'AT_OR_ABOVE')?.amount).toBe(280)
    expect(latestPrice(range, 'KG', 'AT_OR_BELOW')?.amount).toBe(300)
    // Only the highest price says nothing about "or more"
    expect(latestPrice([report(1, { priceMaxLkr: 300 })], 'KG', 'AT_OR_ABOVE')).toBeUndefined()
  })

  it('reaches a target also when it is exactly the same', () => {
    expect(reaches(350, 'AT_OR_ABOVE', 350)).toBe(true)
    expect(reaches(350, 'AT_OR_BELOW', 350)).toBe(true)
    expect(reaches(349.99, 'AT_OR_ABOVE', 350)).toBe(false)
    expect(reaches(350.01, 'AT_OR_BELOW', 350)).toBe(false)
  })
})
