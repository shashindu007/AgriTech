import { describe, expect, it } from 'vitest'
import { areaProblem } from '../schemas/farmSchemas'

describe('area rule (same as the server)', () => {
  it.each(['2', '2.5', '0.125', '.5', '1000000', ' 3 '])('takes %s', (value) => {
    expect(areaProblem(value)).toBeUndefined()
  })

  it.each([
    ['', 'areaRequired'],
    ['two', 'areaRequired'],
    ['1,5', 'areaRequired'],
    ['-1', 'areaRequired'],
    ['1.2345', 'areaDecimals'],
    ['0', 'areaAboveZero'],
    ['0.000', 'areaAboveZero'],
    ['1000000.001', 'areaTooLarge'],
  ])('refuses %j with %s', (value, problem) => {
    expect(areaProblem(value)).toBe(problem)
  })
})
