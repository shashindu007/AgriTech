import { useSearchParams } from 'react-router'
import { readDate, readId } from '../../../lib/addressValues'
import { FIRST_MONTH, LAST_MONTH, firstDayOf, monthOf } from '../components/calendarDays'

export type CalendarView = 'list' | 'month'

/** A month like "2026-12" that the calendar can show. Anything else is ignored. */
function readMonth(value: string | null): string | undefined {
  const real = readDate(value === null ? null : firstDayOf(value)) !== undefined
  return real && value !== null && value >= FIRST_MONTH && value <= LAST_MONTH ? value : undefined
}

/**
 * What the farm calendar shows (ATC-024), kept in the page address, for example
 * /farm/calendar?view=month&month=2026-12&day=2026-12-26&crop=17&costs=1. A reload shows the
 * same. Changes replace the address, so the Back button leaves the calendar at once.
 * @param today the day in Sri Lanka
 */
export function useCalendarAddress(today: string) {
  const [params, setParams] = useSearchParams()
  const month = readMonth(params.get('month')) ?? monthOf(today)
  const asked = readDate(params.get('day'))
  const start = month === monthOf(today) ? today : firstDayOf(month)
  const view: CalendarView = params.get('view') === 'month' ? 'month' : 'list'

  const change = (values: Record<string, string | undefined>) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        for (const [name, value] of Object.entries(values)) {
          if (value) next.set(name, value)
          else next.delete(name)
        }
        return next
      },
      { replace: true },
    )

  return {
    view,
    month,
    /** Always a day of the month: the chosen one, or today, or the first */
    day: asked && monthOf(asked) === month ? asked : start,
    cropId: readId(params.get('crop')),
    costs: params.get('costs') === '1',
    setView: (next: CalendarView) => change({ view: next === 'month' ? 'month' : undefined }),
    setMonth: (next: string) => change({ month: next, day: undefined }),
    setDay: (next: string) => change({ month: monthOf(next), day: next }),
    showToday: () => change({ month: undefined, day: undefined }),
    showLate: () => change({ view: undefined, month: undefined, day: undefined }),
    setCrop: (next: string) => change({ crop: next }),
    setCosts: (next: boolean) => change({ costs: next ? '1' : undefined }),
  }
}
