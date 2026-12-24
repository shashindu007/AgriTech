// When a price report counts as old. Farmers (ATC-050) and administrators (ATC-094) see the same limit.
import { daysSince } from './format'

/** How often a price source publishes */
export type UpdateFrequency = 'DAILY' | 'WEEKLY' | 'MONTHLY'

/**
 * After how many days a report counts as old, by how often its source publishes.
 * A daily source can miss a few days (weekends, holidays), so it gets a week; the others get
 * about two of their own periods.
 */
const OLD_AFTER_DAYS: Record<UpdateFrequency, number> = {
  DAILY: 7,
  WEEKLY: 14,
  MONTHLY: 62,
}

/** The limit for a source. One that does not say how often it updates counts as daily. */
export function oldAfterDays(frequency?: UpdateFrequency | null): number {
  return OLD_AFTER_DAYS[frequency ?? 'DAILY']
}

/** Whether a report of one source is too old ("2026-10-14"). */
export function isReportOld(
  reportDate: string,
  frequency?: UpdateFrequency | null,
  today: Date = new Date(),
): boolean {
  return daysSince(reportDate, today) > oldAfterDays(frequency)
}
