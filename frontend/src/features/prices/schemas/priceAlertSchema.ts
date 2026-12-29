// Form rules for a price alert (ATC-052). The server checks the same. Values are text, as the form
// fields give them. Each message is a key in priceAlerts.json (errors.*).
import { z } from 'zod'
import { isMoney } from '../../../lib/money'
import type { AlertDirection, PriceAlert } from '../api/alertQueries'
import type { PriceFilterOptions, PriceFilters } from '../api/queries'

export const DIRECTIONS = [
  'AT_OR_ABOVE',
  'AT_OR_BELOW',
] as const satisfies readonly AlertDirection[]

export type PriceAlertErrorKey =
  | 'cropRequired'
  | 'priceTypeRequired'
  | 'unitRequired'
  | 'priceRequired'
  | 'priceInvalid'
  | 'notAccepted'

const message = (key: PriceAlertErrorKey) => ({ message: key })

/** @param saved a saved alert keeps its crop, market, price type and unit; only the target changes */
export function priceAlertSchema(saved: boolean) {
  const choice = (key: PriceAlertErrorKey) => (saved ? z.string() : z.string().min(1, message(key)))
  return z.object({
    cropId: choice('cropRequired'),
    priceType: choice('priceTypeRequired'),
    /** "" for any market */
    marketId: z.string(),
    unitId: choice('unitRequired'),
    direction: z.enum(DIRECTIONS),
    /** In rupees for one unit */
    price: z
      .string()
      .trim()
      .min(1, message('priceRequired'))
      .refine(isMoney, message('priceInvalid')),
  })
}

export type PriceAlertValues = z.infer<ReturnType<typeof priceAlertSchema>>

type Row = { id?: number }

type Lists = {
  crops: readonly Row[]
  markets: NonNullable<PriceFilterOptions['markets']>
  units: readonly (Row & { code?: string })[]
}

/**
 * What a new alert starts with: the crop, market and price type that the farmer looked at on the
 * prices page, per kilogram. A crop or market that cannot be chosen (an old link) is left out.
 */
export function newPriceAlert(
  { cropId, marketId, priceType }: PriceFilters,
  { crops, markets, units }: Lists,
): PriceAlertValues {
  const idIn = (rows: readonly Row[], wanted?: number) =>
    String(rows.find(({ id }) => id !== undefined && id === wanted)?.id ?? '')
  return {
    cropId: idIn(crops, cropId),
    priceType: priceType ?? '',
    marketId: idIn(markets, marketId),
    unitId: String(units.find(({ code }) => code === 'KG')?.id ?? ''),
    direction: 'AT_OR_ABOVE',
    price: '',
  }
}

/** A saved alert as the form fields hold it. The unit stays as it is, so the form does not need it. */
export function valuesOf(alert: PriceAlert): PriceAlertValues {
  return {
    cropId: String(alert.crop?.id ?? ''),
    priceType: alert.priceType ?? '',
    marketId: String(alert.market?.id ?? ''),
    unitId: '',
    direction: alert.direction ?? 'AT_OR_ABOVE',
    price: String(alert.targetPriceLkr ?? ''),
  }
}
