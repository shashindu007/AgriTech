// Days ("2026-12-24") and months ("2026-12") of the farm calendar (ATC-024). They are texts, so
// they sort in date order and no time zone can move them.

const DAY_MS = 24 * 60 * 60 * 1000

/** The server accepts days from 2000 to 2100. One year less, because a month also shows days of its neighbours. */
export const FIRST_MONTH = '2001-01'
export const LAST_MONTH = '2099-12'

const toDay = (time: number) => new Date(time).toISOString().slice(0, 10)

export const addDays = (day: string, days: number) => toDay(Date.parse(day) + days * DAY_MS)

export const monthOf = (day: string) => day.slice(0, 7)

export const firstDayOf = (month: string) => `${month}-01`

/** "2026-12" and 1 -> "2027-01" */
export function addMonths(month: string, months: number): string {
  const [year, number] = month.split('-').map(Number)
  return monthOf(toDay(Date.UTC(year, number - 1 + months, 1)))
}

export const lastDayOf = (month: string) => addDays(firstDayOf(addMonths(month, 1)), -1)

/** The weeks a month touches, each from Monday to Sunday. */
export function weeksOf(month: string): string[][] {
  // getUTCDay counts from Sunday
  const daysBefore = (new Date(firstDayOf(month)).getUTCDay() + 6) % 7
  const last = lastDayOf(month)
  const weeks: string[][] = []
  for (let monday = addDays(firstDayOf(month), -daysBefore); monday <= last;) {
    const start = monday
    weeks.push(Array.from({ length: 7 }, (_, index) => addDays(start, index)))
    monday = addDays(monday, 7)
  }
  return weeks
}

// Dates look the same in every language (docs/rules/frontend.md)
const monthName = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'UTC',
  month: 'long',
  year: 'numeric',
})
const weekday = new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', weekday: 'short' })

/** "December 2026" */
export const formatMonth = (month: string) => monthName.format(new Date(firstDayOf(month)))

/** "Mon" */
export const formatWeekday = (day: string) => weekday.format(new Date(day))
