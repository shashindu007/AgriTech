import { describe, expect, it } from 'vitest'
import { formatQuantity, isQuantity } from './quantity'

describe('quantities', () => {
  it.each(['', '1', '0.001', '1250.5', '999999999.999'])('accepts "%s"', (value) => {
    expect(isQuantity(value)).toBe(true)
  })

  it.each(['0', '0.000', '-1', '1.0005', '1000000000', '1,250', 'some'])(
    'refuses "%s"',
    (value) => {
      expect(isQuantity(value)).toBe(false)
    },
  )

  it('shows thousands separators and at most 3 decimals', () => {
    expect(formatQuantity(1250.5)).toBe('1,250.5')
  })
})
