import { formatReportDate } from '../../../lib/format'

const sriLankaDay = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Colombo',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

/**
 * A server time ("2026-11-01T02:30:00Z") as a Sri Lanka calendar day, written like the other
 * dates ("Sun 1 Nov"), so the day never moves with the browser's time zone.
 */
export function formatSriLankaDay(instant: string, today: Date = new Date()): string {
  return formatReportDate(sriLankaDay.format(new Date(instant)), today)
}

/**
 * Today in Sri Lanka as a calendar day ("2026-11-25"), also when the browser is in another time
 * zone, for the latest source date the article form accepts (ATC-042).
 */
export function guidanceToday(now: Date = new Date()): string {
  return sriLankaDay.format(now)
}
