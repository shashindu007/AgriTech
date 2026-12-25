import { describe, expect, it } from 'vitest'
import { areaInUnit, formatArea, fromSquareMetres, rectangleSquareMetres } from './area'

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

  describe('in the unit the reader chose', () => {
    const units = [
      { code: 'ACRE', toSquareMetres: 4046.86 },
      { code: 'HECTARE', toSquareMetres: 10000 },
      { code: 'PERCH', toSquareMetres: 25.292875 },
    ]
    const acre = { areaValue: 1, areaUnitCode: 'ACRE', areaSqM: 4046.86 }
    const hectare = { areaValue: 1, areaUnitCode: 'HECTARE', areaSqM: 10000 }
    const shown = (area: typeof acre, unit: string) => {
      const { value, unitCode } = areaInUnit(area, unit, units)
      return `${formatArea(value)} ${unitCode}`
    }

    it('uses the standard conversions', () => {
      expect(shown(acre, 'PERCH')).toBe('160 PERCH')
      expect(shown(hectare, 'ACRE')).toBe('2.471 ACRE')
      expect(shown(acre, 'HECTARE')).toBe('0.405 HECTARE')
    })

    it.each(['', 'ACRE', 'OLD_UNIT'])('keeps the area as entered for %j', (unit) => {
      expect(areaInUnit(acre, unit, units)).toEqual({
        value: 1,
        unitCode: 'ACRE',
        converted: false,
      })
    })
  })

  it('calculates a rectangle in metres or feet', () => {
    expect(rectangleSquareMetres(30, 20, 'METRE')).toBe(600)
    expect(rectangleSquareMetres(100, 50, 'FOOT')).toBe(464.52)
  })
})
