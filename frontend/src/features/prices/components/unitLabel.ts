import type { TFunction } from 'i18next'
import { nameIn } from '../../../lib/names'
import type { MarketPrice } from '../api/queries'

const UNIT_CODES = ['ACRE', 'HECTARE', 'PERCH', 'SQ_M', 'KG', 'G', 'TONNE', 'L', 'PIECE'] as const

/**
 * The unit of a price. Known units get a short label ("kg"). A unit added later uses the name the
 * server sends, so it shows correctly without a change here.
 */
export function unitLabel(
  unit: MarketPrice['unit'],
  t: TFunction<'prices'>,
  language: string,
): string {
  const known = UNIT_CODES.find((code) => code === unit?.code)
  return known ? t(`unit.${known}`) : nameIn(unit, language) || (unit?.code ?? '')
}
