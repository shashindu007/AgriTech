import { todayInSriLanka } from '../../../lib/format'
import type { Reminder } from '../api/reminderQueries'

export const REMINDER_GROUPS = ['late', 'today', 'week', 'later'] as const

export type ReminderGroup = (typeof REMINDER_GROUPS)[number]

const DAY_MS = 24 * 60 * 60 * 1000

/** Where a reminder is shown. Days are calendar days in Sri Lanka, wherever the phone is. */
export function groupOf(reminder: Reminder, now: Date): ReminderGroup {
  const due = new Date(reminder.dueAt ?? '')
  if (due.getTime() < now.getTime()) return 'late'
  const day = todayInSriLanka(due)
  if (day === todayInSriLanka(now)) return 'today'
  const lastDayOfWeek = todayInSriLanka(new Date(now.getTime() + 7 * DAY_MS))
  return day <= lastDayOfWeek ? 'week' : 'later'
}
