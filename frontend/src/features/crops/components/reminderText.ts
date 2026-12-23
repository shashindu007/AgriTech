import { ApiError } from '../../../api/client'
import { nameIn } from '../../../lib/names'
import type { Reminder } from '../api/reminderQueries'

/** "Beans · North Field", or "" for work without a place. */
export function placeText(reminder: Reminder, language: string): string {
  return [nameIn(reminder.crop, language), reminder.plotName].filter(Boolean).join(' · ')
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
