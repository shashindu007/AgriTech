// Form rules for a task reminder (ATC-036). The server checks the same rules (crops
// ReminderRules). Values are text, as the form fields give them. Each message is a key in
// reminders.json (errors.*).
import { z } from 'zod'
import { todayInSriLanka } from '../../../lib/format'
import { isDateTime, toFieldValue, toInstant } from '../../../lib/sriLankaTime'
import type { Reminder } from '../api/reminderQueries'

export const REMINDER_TYPES = ['PLANTING', 'WATERING', 'FERTILIZER', 'HARVEST', 'OTHER'] as const

/** The choices for repeating; "days" shows a field for the number of days. */
export const REPEATS = ['no', 'day', 'week', 'days'] as const

export type ReminderErrorKey =
  | 'typeRequired'
  | 'placeRequired'
  | 'titleRequired'
  | 'titleTooLong'
  | 'timeRequired'
  | 'timeInvalid'
  | 'timeInPast'
  | 'timeTooFar'
  | 'daysInvalid'
  | 'untilTooEarly'
  | 'untilTooLate'

const MAX_TITLE = 120
const MAX_DAYS = 60
const DAY_MS = 24 * 60 * 60 * 1000
const FURTHEST_MS = 2 * 365 * DAY_MS
const FURTHEST_LAST_DAY_MS = 10 * 365 * DAY_MS

const message = (key: ReminderErrorKey) => ({ message: key })

const isDays = (value: string) =>
  /^\d{1,2}$/.test(value) && Number(value) >= 1 && Number(value) <= MAX_DAYS

/** False also for a day that does not exist, such as one with 5 digits in the year. */
const isNearLastDay = (day: string) =>
  new Date(day).getTime() - new Date(todayInSriLanka()).getTime() <= FURTHEST_LAST_DAY_MS

/**
 * @param savedTime the time of the reminder before a change, as the field holds it: a late
 * reminder may keep it
 */
export function reminderSchema(savedTime?: string) {
  // An empty or wrong time already has its own message
  const isNewTime = (time: string) => isDateTime(time) && time !== savedTime
  const fromNow = (time: string) => new Date(toInstant(time)).getTime() - Date.now()
  return z
    .object({
      /** One of REMINDER_TYPES, or "" before a choice */
      reminderType: z.string().min(1, message('typeRequired')),
      /** "crop:21", "plot:9" or "" */
      place: z.string(),
      title: z.string().trim().max(MAX_TITLE, message('titleTooLong')),
      dueAt: z
        .string()
        .min(1, message('timeRequired'))
        .refine((time) => time === '' || isDateTime(time), message('timeInvalid'))
        .refine((time) => !isNewTime(time) || fromNow(time) > 0, message('timeInPast'))
        .refine((time) => !isNewTime(time) || fromNow(time) <= FURTHEST_MS, message('timeTooFar')),
      repeat: z.enum(REPEATS),
      days: z.string().trim(),
      repeatUntil: z.string(),
    })
    .refine(
      ({ reminderType, place }) => reminderType === '' || reminderType === 'OTHER' || place !== '',
      { ...message('placeRequired'), path: ['place'] },
    )
    .refine(({ reminderType, title }) => reminderType !== 'OTHER' || title !== '', {
      ...message('titleRequired'),
      path: ['title'],
    })
    .refine(({ repeat, days }) => repeat !== 'days' || isDays(days), {
      ...message('daysInvalid'),
      path: ['days'],
    })
    .refine(
      // ISO dates sort as text in date order
      ({ repeat, repeatUntil, dueAt }) =>
        repeat === 'no' || repeatUntil === '' || repeatUntil >= dueAt.slice(0, 10),
      { ...message('untilTooEarly'), path: ['repeatUntil'] },
    )
    .refine(
      ({ repeat, repeatUntil }) =>
        repeat === 'no' || repeatUntil === '' || isNearLastDay(repeatUntil),
      { ...message('untilTooLate'), path: ['repeatUntil'] },
    )
}

export type ReminderValues = z.infer<ReturnType<typeof reminderSchema>>

/** Every how many days it repeats, or undefined when it does not. */
export function repeatDays({
  repeat,
  days,
}: Pick<ReminderValues, 'repeat' | 'days'>): number | undefined {
  return { no: undefined, day: 1, week: 7, days: Number(days) }[repeat]
}

/** A new reminder: tomorrow at 6:00 am, when farm work starts. The farmer can change it. */
export function newReminder(now: Date = new Date()): ReminderValues {
  const tomorrow = toFieldValue(new Date(now.getTime() + DAY_MS).toISOString()).slice(0, 10)
  return {
    reminderType: '',
    place: '',
    title: '',
    dueAt: `${tomorrow}T06:00`,
    repeat: 'no',
    days: '',
    repeatUntil: '',
  }
}

/** The crop or plot of a saved reminder, as the drop-down holds it. */
export function placeOf(reminder: Reminder): string {
  if (reminder.cropCycleId != null) return `crop:${String(reminder.cropCycleId)}`
  return reminder.plotId != null ? `plot:${String(reminder.plotId)}` : ''
}

/** A saved reminder as the form fields hold it. */
export function valuesOf(reminder: Reminder): ReminderValues {
  const every = reminder.repeatEveryDays
  const repeat = every == null ? 'no' : every === 1 ? 'day' : every === 7 ? 'week' : 'days'
  return {
    reminderType: reminder.reminderType ?? '',
    place: placeOf(reminder),
    title: reminder.title ?? '',
    dueAt: toFieldValue(reminder.dueAt),
    repeat,
    days: repeat === 'days' ? String(every) : '',
    repeatUntil: reminder.repeatUntil ?? '',
  }
}
