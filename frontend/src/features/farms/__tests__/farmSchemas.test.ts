import { describe, expect, it } from 'vitest'
import { coordinateProblem } from '../../../lib/coordinates'
import { areaProblem, lengthProblem } from '../schemas/farmSchemas'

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

describe('length and width rule (same as the server)', () => {
  it.each(['30', '12.5', '0.001', '10000'])('takes %s', (value) => {
    expect(lengthProblem(value)).toBeUndefined()
  })

  it.each([
    ['', 'lengthRequired'],
    ['long', 'lengthRequired'],
    ['0', 'lengthRequired'],
    ['-5', 'lengthRequired'],
    ['1.2345', 'areaDecimals'],
    ['10000.5', 'lengthTooLarge'],
  ])('refuses %j with %s', (value, problem) => {
    expect(lengthProblem(value)).toBe(problem)
  })
})

describe('place of a plot (same as the server)', () => {
  it.each([
    ['latitude', '7.2917', '80.6417', undefined],
    ['longitude', ' 80.6417 ', '7.2917', undefined],
    ['latitude', '', '', undefined],
    ['latitude', '', '80.6417', 'locationIncomplete'],
    ['longitude', '', '7.2917', 'locationIncomplete'],
    ['latitude', '80.6417', '7.2917', 'latitudeRange'],
    ['longitude', '7.2917', '80.6417', 'longitudeRange'],
    ['latitude', 'north', '80.6417', 'latitudeRange'],
  ] as const)('%s %j with the other %j gives %s', (which, value, other, problem) => {
    expect(coordinateProblem(which, value, other)).toBe(problem)
  })
})
