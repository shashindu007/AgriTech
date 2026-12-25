import { todayInSriLanka } from '../../../lib/format'

const DAY_MS = 24 * 60 * 60 * 1000

/** The server sends today and the next 6 days (ForecastRules.DAYS). */
const LAST_DAY_AHEAD = 6

/** A forecast further ahead changes often. The weather alerts also stop here (docs/weather.md). */
const STEADY_DAYS_AHEAD = 2

export type TaskDay = {
  /** The day to show the forecast of ("2026-12-25"), or null when it is too far ahead */
  date: string | null
  /** The day of the task is over, so the date is today: the work would be done now */
  late: boolean
  /** Far enough ahead that the forecast will probably change */
  canChange: boolean
}

/** Which day's forecast belongs to a task (ATC-037). Days are calendar days in Sri Lanka. */
export function taskDay(dueAt: string, now: Date = new Date()): TaskDay {
  const due = todayInSriLanka(new Date(dueAt))
  const today = todayInSriLanka(now)
  // Sri Lanka has no clock changes, so every day there is 24 hours long
  const ahead = (days: number) => todayInSriLanka(new Date(now.getTime() + days * DAY_MS))
  if (due < today) return { date: today, late: true, canChange: false }
  if (due > ahead(LAST_DAY_AHEAD)) return { date: null, late: false, canChange: true }
  return { date: due, late: false, canChange: due > ahead(STEADY_DAYS_AHEAD) }
}
