import { describe, expect, it } from 'vitest'
import {
  addMonths,
  formatMonth,
  formatWeekday,
  lastDayOf,
  weeksOf,
} from '../components/calendarDays'
import { newReminder } from '../schemas/reminderSchemas'

describe('days of the farm calendar (ATC-024)', () => {
  it('goes over the end of a year', () => {
    expect(addMonths('2026-12', 1)).toBe('2027-01')
    expect(addMonths('2027-01', -1)).toBe('2026-12')
  })

  it('knows the last day of a month', () => {
    expect(lastDayOf('2026-12')).toBe('2026-12-31')
    expect(lastDayOf('2027-02')).toBe('2027-02-28')
    expect(lastDayOf('2028-02')).toBe('2028-02-29')
  })

  it('shows whole weeks from Monday to Sunday', () => {
    const december = weeksOf('2026-12')
    expect(december).toHaveLength(5)
    expect(december[0][0]).toBe('2026-11-30')
    expect(december[4][6]).toBe('2027-01-03')
    // Starts on a Monday and has 28 days, so there are no other days
    expect(weeksOf('2027-02')).toHaveLength(4)
    // Starts on a Sunday
    expect(weeksOf('2026-11')[0]).toContain('2026-11-01')
    expect(weeksOf('2026-11')).toHaveLength(6)
  })

  it('writes months and days the same in every language', () => {
    expect(formatMonth('2026-12')).toBe('December 2026')
    expect(formatWeekday('2026-11-30')).toBe('Mon')
  })
})

describe('a new reminder from the calendar', () => {
  // 10:20 am in Sri Lanka
  const now = new Date('2026-12-24T04:50:00Z')

  it('starts at 6:00 am on the chosen day, with the chosen crop', () => {
    expect(newReminder(now, { day: '2026-12-26', place: 'crop:21' })).toMatchObject({
      dueAt: '2026-12-26T06:00',
      place: 'crop:21',
    })
  })

  it('starts at the next full hour today', () => {
    expect(newReminder(now, { day: '2026-12-24' }).dueAt).toBe('2026-12-24T11:00')
  })

  it('starts tomorrow late in the evening or for a day that is over', () => {
    // 11:30 pm in Sri Lanka
    const evening = new Date('2026-12-24T18:00:00Z')
    expect(newReminder(evening, { day: '2026-12-24' }).dueAt).toBe('2026-12-25T06:00')
    expect(newReminder(now, { day: '2026-12-01' }).dueAt).toBe('2026-12-25T06:00')
  })
})
