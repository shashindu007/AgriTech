import { daysSince } from '../../../lib/format'
import { oldAfterDays } from '../../../lib/priceAge'
import type { MarketPrice } from '../api/queries'

/**
 * True when a report date is too old for every source in it, so the screen can label it
 * "Old price" (docs/rules/README.md: old data is labelled as old).
 */
export function isOldReport(
  reportDate: string,
  prices: readonly MarketPrice[],
  today: Date = new Date(),
): boolean {
  if (!reportDate) {
    return false
  }
  const limits = prices.map(({ source }) => oldAfterDays(source?.updateFrequency))
  return daysSince(reportDate, today) > Math.max(oldAfterDays(), ...limits)
}
