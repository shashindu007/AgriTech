// Land areas (ATC-012, ATC-013). Every page converts and rounds an area here, so the same plot
// never shows two different numbers.

/** The most decimals an area is shown with, the same as the server saves */
const AREA_DECIMALS = 3

/** Exactly 0.3048 m, by definition */
const METRES_PER_FOOT = 0.3048

/** A saved area: as entered, and the same in square metres */
export type SavedArea = { areaValue?: number; areaUnitCode?: string; areaSqM?: number }

type AreaUnit = { code?: string; toSquareMetres?: number }

/** The units for the length and width of a plot */
export type LengthUnit = 'METRE' | 'FOOT'

/** An area as every screen shows it: 4,046.86 (the same in every language). */
export function formatArea(value: number | undefined): string {
  return (value ?? 0).toLocaleString('en-LK', { maximumFractionDigits: AREA_DECIMALS })
}

/**
 * An area in another unit.
 * @param toSquareMetres how many square metres one of that unit is
 */
export function fromSquareMetres(squareMetres: number, toSquareMetres: number): number {
  return squareMetres / toSquareMetres
}

/**
 * A saved area in the unit the reader chose. It stays as entered when nothing is chosen, when it
 * was entered in that unit (so no rounding changes it), or when the unit is unknown.
 * @param displayUnit the code of the chosen unit, or ''
 */
export function areaInUnit(
  area: SavedArea,
  displayUnit: string,
  units: readonly AreaUnit[] = [],
): { value: number | undefined; unitCode: string | undefined; converted: boolean } {
  const toSquareMetres = units.find((unit) => unit.code === displayUnit)?.toSquareMetres
  if (!toSquareMetres || area.areaSqM === undefined || displayUnit === area.areaUnitCode) {
    return { value: area.areaValue, unitCode: area.areaUnitCode, converted: false }
  }
  return {
    value: fromSquareMetres(area.areaSqM, toSquareMetres),
    unitCode: displayUnit,
    converted: true,
  }
}

/**
 * The area of a rectangle in square metres, rounded to 2 decimals like on the server, which does
 * the calculation that is saved.
 */
export function rectangleSquareMetres(length: number, width: number, unit: LengthUnit): number {
  const metres = unit === 'FOOT' ? METRES_PER_FOOT : 1
  return Math.round(length * metres * (width * metres) * 100) / 100
}
