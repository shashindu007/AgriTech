// Money and dates look the same in every language (docs/rules/frontend.md), so these use fixed
// formats instead of the user's language.
import { once } from './once'

const wholeRupees = once(() => new Intl.NumberFormat('en-LK', { maximumFractionDigits: 0 }))
const rupeesAndCents = once(
  () =>
    new Intl.NumberFormat('en-LK', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    }),
)

/** Rupees with thousands separators: 1250 -> "Rs 1,250", 380.5 -> "Rs 380.50". */
export function formatRupees(amount: number): string {
  return `Rs ${formatAmount(amount)}`
}

/** The number only, without "Rs": 1250 -> "1,250", 380.5 -> "380.50". */
export function formatAmount(amount: number): string {
  return Number.isInteger(amount) ? wholeRupees().format(amount) : rupeesAndCents().format(amount)
}

const shortDate = once(
  () =>
    new Intl.DateTimeFormat('en-GB', {
      weekday: 'short',
      day: 'numeric',
      month: 'short',
    }),
)

/** A server date ("2026-10-14") as a calendar day, so the time zone can never move it. */
function calendarDay(isoDate: string): Date {
  const [year, month, day] = isoDate.split('-').map(Number)
  return new Date(year, month - 1, day)
}

/**
 * A report date from the server ("2026-10-14") as "Wed 14 Oct", like the Home prices card.
 * A date from another year gets the year too ("Tue 14 Oct 2025"), so an old price never
 * looks like this year's.
 */
export function formatReportDate(isoDate: string, today: Date = new Date()): string {
  const date = calendarDay(isoDate)
  const text = shortDate().format(date).replace(',', '')
  return date.getFullYear() === today.getFullYear() ? text : `${text} ${date.getFullYear()}`
}

const fullDate = once(
  () => new Intl.DateTimeFormat('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }),
)

/** A server date with its year: "2026-10-14" -> "14 Oct 2026". For papers, which are read later. */
export function formatFullDate(isoDate: string): string {
  return isoDate ? fullDate().format(calendarDay(isoDate)) : ''
}

// Sri Lanka time for every user, so a farmer abroad or a wrong phone clock still sees the
// time the way the rest of the app shows it (docs/rules/api.md)
const sriLankaDateTime = once(
  () =>
    new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Colombo',
      weekday: 'short',
      day: 'numeric',
      month: 'short',
      year: 'numeric',
      hour: 'numeric',
      minute: '2-digit',
      hour12: true,
    }),
)

/** The parts of a moment in Sri Lanka time, by name ("weekday", "hour", ...). */
function sriLankaParts(moment: Date): Record<string, string> {
  return Object.fromEntries(
    sriLankaDateTime()
      .formatToParts(moment)
      .map((part) => [part.type, part.value]),
  )
}

/**
 * When something was saved, from the server ("2026-11-25T05:00:00Z"), as
 * "Wed 25 Nov, 10:30 am" in Sri Lanka time. A time from another year gets the year too
 * ("Tue 25 Nov 2025, 10:30 am"), the same rule as {@link formatReportDate}.
 */
export function formatUpdatedAt(isoTime: string, today: Date = new Date()): string {
  const time = sriLankaParts(new Date(isoTime))
  const thisYear = sriLankaParts(today).year
  const day = `${time.weekday} ${time.day} ${time.month}`
  const year = time.year === thisYear ? '' : ` ${time.year}`
  return `${day}${year}, ${time.hour}:${time.minute} ${time.dayPeriod.toLowerCase()}`
}

const MS_PER_DAY = 24 * 60 * 60 * 1000

/** Whole days from a server date ("2026-10-14") to today. 0 = today. */
export function daysSince(isoDate: string, today: Date = new Date()): number {
  const start = calendarDay(isoDate)
  const end = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  // Math.round, because a day with a clock change is 23 or 25 hours long
  return Math.round((end.getTime() - start.getTime()) / MS_PER_DAY)
}

/** A server date some days later: 7 days after "2026-12-28" is "2027-01-04". */
export function daysAfter(isoDate: string, days: number): string {
  // In UTC every day has 24 hours, so a clock change can never move the day
  return new Date(Date.parse(isoDate) + days * MS_PER_DAY).toISOString().slice(0, 10)
}

const sriLankaDay = once(
  () =>
    new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Asia/Colombo',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    }),
)

/**
 * Today in Sri Lanka as a server date ("2026-11-25"), also when the browser is in another time
 * zone. The server checks report dates against the same day.
 */
export function todayInSriLanka(now: Date = new Date()): string {
  return sriLankaDay().format(now)
}
