import { describe, expect, it } from 'vitest'
import { toFieldValue } from '../../../lib/sriLankaTime'
import type { Reminder } from '../api/reminderQueries'
import { groupOf } from '../components/reminderGroups'
import {
  newReminder,
  reminderSchema,
  repeatDays,
  valuesOf,
  type ReminderValues,
} from '../schemas/reminderSchemas'

const watering: ReminderValues = {
  ...newReminder(),
  reminderType: 'WATERING',
  place: 'crop:21',
}

const errorsOf = (values: ReminderValues, savedTime?: string) => {
  const result = reminderSchema(savedTime).safeParse(values)
  return result.success
    ? {}
    : Object.fromEntries(result.error.issues.map((issue) => [issue.path[0], issue.message]))
}

describe('Reminder form rules (ATC-036)', () => {
  it('starts a new reminder tomorrow at 6:00 am in Sri Lanka', () => {
    // 11:30 pm on 31 December in Sri Lanka
    expect(newReminder(new Date('2026-12-31T18:00:00Z')).dueAt).toBe('2027-01-01T06:00')
    // Half past midnight on 1 January in Sri Lanka, still 31 December in UTC
    expect(newReminder(new Date('2026-12-31T19:00:00Z')).dueAt).toBe('2027-01-02T06:00')
  })

  it('needs a crop or plot for farm work, and a title for other work', () => {
    expect(errorsOf(watering)).toEqual({})
    expect(errorsOf({ ...watering, place: '' })).toEqual({ place: 'placeRequired' })
    expect(errorsOf({ ...watering, reminderType: 'OTHER', place: '', title: '  ' })).toEqual({
      title: 'titleRequired',
    })
    expect(errorsOf({ ...watering, reminderType: 'OTHER', place: '', title: 'Buy seeds' })).toEqual(
      {},
    )
  })

  it('needs a time in the future, but a late reminder may keep its time', () => {
    const late = { ...watering, dueAt: '2020-01-01T06:00' }
    expect(errorsOf(late)).toEqual({ dueAt: 'timeInPast' })
    expect(errorsOf(late, '2020-01-01T06:00')).toEqual({})
    expect(errorsOf({ ...watering, dueAt: '2099-01-01T06:00' })).toEqual({ dueAt: 'timeTooFar' })
    expect(errorsOf({ ...watering, dueAt: '' })).toMatchObject({ dueAt: 'timeRequired' })
  })

  it('refuses a year with 5 digits, which a browser accepts', () => {
    expect(errorsOf({ ...watering, dueAt: '20262-12-24T06:00' })).toEqual({ dueAt: 'timeInvalid' })
    expect(errorsOf({ ...watering, repeat: 'day', repeatUntil: '20262-12-24' })).toEqual({
      repeatUntil: 'untilTooLate',
    })
  })

  it('repeats for 10 years at most', () => {
    const inDays = (days: number) =>
      toFieldValue(new Date(Date.now() + days * 24 * 60 * 60 * 1000).toISOString()).slice(0, 10)
    expect(errorsOf({ ...watering, repeat: 'day', repeatUntil: inDays(3650) })).toEqual({})
    expect(errorsOf({ ...watering, repeat: 'day', repeatUntil: inDays(3651) })).toEqual({
      repeatUntil: 'untilTooLate',
    })
  })

  it.each(['', '0', '61', '1.5', 'two'])('does not repeat every "%s" days', (days) => {
    expect(errorsOf({ ...watering, repeat: 'days', days })).toEqual({ days: 'daysInvalid' })
  })

  it('checks the last day only when the reminder repeats', () => {
    const early = { ...watering, repeatUntil: '2020-01-01' }
    expect(errorsOf(early)).toEqual({})
    expect(errorsOf({ ...early, repeat: 'day' })).toEqual({ repeatUntil: 'untilTooEarly' })
    expect(
      errorsOf({ ...watering, repeat: 'day', repeatUntil: watering.dueAt.slice(0, 10) }),
    ).toEqual({})
  })

  it.each([
    [undefined, 'no'],
    [1, 'day'],
    [7, 'week'],
    [3, 'days'],
  ])('reads and writes "every %s days"', (repeatEveryDays, repeat) => {
    const values = valuesOf({ reminderType: 'WATERING', repeatEveryDays })
    expect(values.repeat).toBe(repeat)
    expect(repeatDays(values)).toBe(repeatEveryDays)
  })
})

describe('Reminder groups (ATC-036)', () => {
  // 11:00 pm on 22 December in Sri Lanka
  const now = new Date('2026-12-22T17:30:00Z')

  it.each([
    ['2026-12-22T17:29:00Z', 'late'],
    ['2026-12-22T18:29:00Z', 'today'],
    // Midnight in Sri Lanka, still the 22nd in UTC
    ['2026-12-22T18:30:00Z', 'week'],
    ['2026-12-29T18:29:00Z', 'week'],
    ['2026-12-29T18:30:00Z', 'later'],
  ])('puts %s in "%s" by the day in Sri Lanka', (dueAt, group) => {
    expect(groupOf({ dueAt } as Reminder, now)).toBe(group)
  })
})
