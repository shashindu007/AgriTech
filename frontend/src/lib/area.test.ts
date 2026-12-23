import { describe, expect, it } from 'vitest'
import { formatArea, fromSquareMetres, rectangleSquareMetres } from './area'

describe('land areas', () => {
  it.each([
    [4046.86, '4,046.86'],
    [0.14826, '0.148'],
    [2, '2'],
    [undefined, '0'],
  ])('shows %s as %s', (value, text) => {
    expect(formatArea(value)).toBe(text)
  })

  it('converts square metres to another unit', () => {
    expect(fromSquareMetres(20000, 10000)).toBe(2)
  })

  it('calculates a rectangle in metres or feet', () => {
    expect(rectangleSquareMetres(30, 20, 'METRE')).toBe(600)
    expect(rectangleSquareMetres(100, 50, 'FOOT')).toBe(464.52)
  })
})
