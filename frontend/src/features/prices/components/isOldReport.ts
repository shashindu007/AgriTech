import { daysSince } from '../../../lib/format'
import type { MarketPrice } from '../api/queries'

type UpdateFrequency = NonNullable<NonNullable<MarketPrice['source']>['updateFrequency']>

/**
 * After how many days a report counts as old, by how often its source publishes.
 * A daily source can miss a few days (weekends, holidays), so it gets a week; the others get
 * about two of their own periods.
 */
export const OLD_AFTER_DAYS: Record<UpdateFrequency, number> = {
  DAILY: 7,
  WEEKLY: 14,
  MONTHLY: 62,
}

/** For a source that does not say how often it updates. */
const DEFAULT_OLD_AFTER_DAYS = OLD_AFTER_DAYS.DAILY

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
  const limits = prices.map(({ source }) =>
    source?.updateFrequency ? OLD_AFTER_DAYS[source.updateFrequency] : DEFAULT_OLD_AFTER_DAYS,
  )
  const oldAfter = Math.max(DEFAULT_OLD_AFTER_DAYS, ...limits)
  return daysSince(reportDate, today) > oldAfter
}
