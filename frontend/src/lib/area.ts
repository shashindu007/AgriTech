// Land areas (ATC-012, ATC-013). Every page converts and rounds an area here, so the same plot
// never shows two different numbers.

/** The most decimals an area is shown with, the same as the server saves */
const AREA_DECIMALS = 3

/** Exactly 0.3048 m, by definition */
const METRES_PER_FOOT = 0.3048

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
 * The area of a rectangle in square metres, rounded to 2 decimals like on the server, which does
 * the calculation that is saved.
 */
export function rectangleSquareMetres(length: number, width: number, unit: LengthUnit): number {
  const metres = unit === 'FOOT' ? METRES_PER_FOOT : 1
  return Math.round(length * metres * (width * metres) * 100) / 100
}
