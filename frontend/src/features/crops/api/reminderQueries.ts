// Reads the signed-in farmer's task reminders (ATC-036).
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Reminder = components['schemas']['ReminderResponse']

export const reminderKeys = {
  all: ['crops', 'reminders'] as const,
  list: (status: 'OPEN' | 'DONE') => ['crops', 'reminders', status] as const,
}

/** Asked again, so a reminder moves to "Late" on a page that stays open */
const REFRESH = 5 * 60 * 1000

/**
 * My open reminders, the earliest first. Without internet the request must fail, not wait, so the
 * farmer sees a message instead of "Loading" for ever.
 */
export function useOpenReminders() {
  return useQuery({
    queryKey: reminderKeys.list('OPEN'),
    queryFn: ({ signal }) => api.get<Reminder[]>('/api/crops/reminders?status=OPEN', signal),
    networkMode: 'always',
    refetchOnReconnect: true,
    refetchInterval: REFRESH,
  })
}

/** The last reminders I marked as done, the newest first. */
export function useDoneReminders() {
  return useQuery({
    queryKey: reminderKeys.list('DONE'),
    queryFn: ({ signal }) => api.get<Reminder[]>('/api/crops/reminders?status=DONE', signal),
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}
