import { describe, expect, it } from 'vitest'
import { priceListPath } from '../api/queries'
import { datesBackwards, readPriceFilters, unknownFilters } from '../hooks/usePriceFilters'

const read = (query: string) => readPriceFilters(new URLSearchParams(query))

describe('readPriceFilters', () => {
  it('reads every filter from the page address', () => {
    expect(read('cropId=3&marketId=2&priceType=RETAIL&from=2026-11-01&to=2026-11-25')).toEqual({
      cropId: 3,
      marketId: 2,
      priceType: 'RETAIL',
      from: '2026-11-01',
      to: '2026-11-25',
    })
  })

  it('leaves out filters that are not there', () => {
    expect(read('')).toEqual({})
    expect(read('page=2&cropId=3')).toEqual({ cropId: 3 })
  })

  it('ignores IDs that are not whole numbers from 1', () => {
    expect(read('cropId=0&marketId=-2')).toEqual({})
    expect(read('cropId=3.5&marketId=abc')).toEqual({})
    expect(read('cropId=99999999999')).toEqual({})
  })

  it('ignores unknown price types', () => {
    expect(read('priceType=retail&priceType=CHEAP')).toEqual({})
  })

  it('ignores days that do not exist or have the wrong form', () => {
    expect(read('from=2026-02-30&to=2026-13-01')).toEqual({})
    expect(read('from=1-11-2026&to=2026/11/25')).toEqual({})
  })
})

describe('datesBackwards', () => {
  it('is true only when "to" is before "from"', () => {
    expect(datesBackwards({ from: '2026-11-25', to: '2026-11-01' })).toBe(true)
    expect(datesBackwards({ from: '2026-11-01', to: '2026-11-01' })).toBe(false)
    expect(datesBackwards({ from: '2026-11-01' })).toBe(false)
  })
})

describe('unknownFilters', () => {
  const options = {
    crops: [{ id: 3, nameEn: 'Beans' }],
    markets: [{ id: 2, name: 'Dambulla DEC', districtId: 5 }],
  }

  it('finds a crop or market that is not in the filter lists', () => {
    expect(unknownFilters({ cropId: 999, marketId: 2 }, options)).toEqual(['cropId'])
    expect(unknownFilters({ cropId: 3, marketId: 888 }, options)).toEqual(['marketId'])
    expect(unknownFilters({ cropId: 999, marketId: 888 }, options)).toEqual(['cropId', 'marketId'])
  })

  it('keeps known IDs and the other filters', () => {
    expect(unknownFilters({ cropId: 3, marketId: 2, priceType: 'RETAIL' }, options)).toEqual([])
    expect(unknownFilters({ from: '2026-11-01' }, options)).toEqual([])
  })

  it('treats every ID as unknown when there are no lists at all', () => {
    expect(unknownFilters({ cropId: 3, marketId: 2 }, {})).toEqual(['cropId', 'marketId'])
  })
})

describe('priceListPath', () => {
  it('adds only the chosen filters after the page', () => {
    expect(priceListPath(0)).toBe('/api/prices/market-prices?page=0&size=20')
    expect(priceListPath(1, { cropId: 3, to: '2026-11-25' })).toBe(
      '/api/prices/market-prices?page=1&size=20&cropId=3&to=2026-11-25',
    )
  })
})
