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
export function formatPublishedDay(instant: string, today: Date = new Date()): string {
  return formatReportDate(sriLankaDay.format(new Date(instant)), today)
}
