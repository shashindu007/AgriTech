import { describe, expect, it } from 'vitest'
import { isMoney, totalOf } from './money'

describe('money', () => {
  it.each(['', '1', '0.01', '150.5', '9999999999.99'])('accepts "%s"', (value) => {
    expect(isMoney(value)).toBe(true)
  })

  it.each(['0', '-1', '1.005', '10000000000', '1,250', 'some'])('refuses "%s"', (value) => {
    expect(isMoney(value)).toBe(false)
  })

  // The same examples as OfferRulesTests on the server
  it.each([
    [150, 100, 15000],
    [150.5, 2.5, 376.25],
    [0.01, 0.5, 0.01],
    [0.01, 0.499, 0],
    [33.33, 0.333, 11.1],
    [1.15, 100, 115],
  ])('%d × %d = %d', (price, quantity, total) => {
    expect(totalOf(price, quantity)).toBe(total)
  })
})
