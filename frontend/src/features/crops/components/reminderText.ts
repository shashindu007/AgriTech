import type { TFunction } from 'i18next'
import { ApiError } from '../../../api/client'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { Reminder } from '../api/reminderQueries'

/** "Beans · North Field", or "" for work without a place. */
export function placeText(reminder: Reminder, language: string): string {
  return [nameIn(reminder.crop, language), reminder.plotName].filter(Boolean).join(' · ')
}

/** "Every 3 days until Thu 31 Dec", or undefined when it does not repeat. */
export function repeatText(
  { repeatEveryDays: every, repeatUntil }: Reminder,
  t: TFunction<'reminders'>,
): string | undefined {
  if (every == null) return undefined
  const words = { 1: t('repeat.day'), 7: t('repeat.week') }
  const rule = words[every as 1 | 7] ?? t('row.everyDays', { days: every })
  return repeatUntil ? `${rule} ${t('row.until', { date: formatReportDate(repeatUntil) })}` : rule
}

/** What a failed change means for the farmer: a key in reminders.json (problem.*). */
export function problemKey(error: unknown): 'checkFields' | 'notFound' | 'conflict' | 'saveFailed' {
  if (error instanceof ApiError) {
    if (error.status === 400) return 'checkFields'
    if (error.status === 404) return 'notFound'
    if (error.status === 409) return 'conflict'
  }
  return 'saveFailed'
}
