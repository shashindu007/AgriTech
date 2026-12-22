// Changes to the signed-in farmer's task reminders (ATC-036).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { toInstant } from '../../../lib/sriLankaTime'
import { repeatDays, type ReminderValues } from '../schemas/reminderSchemas'
import { reminderKeys, type Reminder } from './reminderQueries'

type SaveReminder = components['schemas']['SaveReminderRequest']
type FinishedReminder = components['schemas']['FinishedReminderResponse']

/** The form's texts as the server wants them, and null for what was left empty. */
function toRequest(values: ReminderValues): SaveReminder {
  const [kind, id] = values.place.split(':')
  const everyDays = repeatDays(values)
  return {
    reminderType: values.reminderType as SaveReminder['reminderType'],
    title: values.title || null,
    cropCycleId: kind === 'crop' ? Number(id) : null,
    plotId: kind === 'plot' ? Number(id) : null,
    dueAt: toInstant(values.dueAt),
    repeatEveryDays: everyDays ?? null,
    repeatUntil: everyDays ? values.repeatUntil || null : null,
  }
}

/** Loads the lists again, also after an error: the reminder may be done on another phone. */
function useReload() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: reminderKeys.all })
}

/** Saves a new reminder, or the changed one with this id. */
export function useSaveReminder(id?: number) {
  return useMutation({
    mutationFn: (values: ReminderValues) =>
      id === undefined
        ? api.post<Reminder>('/api/crops/reminders', toRequest(values))
        : api.put<Reminder>(`/api/crops/reminders/${String(id)}`, toRequest(values)),
    onSettled: useReload(),
  })
}

export type ReminderAction = { id: number; action: 'done' | 'skip' | 'reopen' | 'remove' }

/** One tap on a reminder. Done and skip answer with the next one when it repeats. */
export function useReminderAction() {
  return useMutation({
    mutationFn: async ({ id, action }: ReminderAction): Promise<FinishedReminder> => {
      const address = `/api/crops/reminders/${String(id)}`
      if (action === 'remove') {
        await api.delete(address)
        return {}
      }
      if (action === 'reopen') {
        return { reminder: await api.post<Reminder>(`${address}/reopen`) }
      }
      return api.post<FinishedReminder>(`${address}/${action}`)
    },
    onSettled: useReload(),
  })
}
