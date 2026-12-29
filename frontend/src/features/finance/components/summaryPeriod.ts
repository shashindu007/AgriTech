// The days of a money summary (ATC-030). Days are server dates ("2026-12-31"), so comparing the
// texts compares the days. The rules are the same as on the server (SummaryRules).

export type Period = { from: string; to: string }

export const QUICK_PERIODS = ['month', 'quarter', 'year'] as const
export type QuickPeriod = (typeof QUICK_PERIODS)[number]

const MOST_YEARS = 5

/** The first day of the month some months before this day. */
function monthStart(day: string, monthsBefore: number): string {
  const [year, month] = day.split('-').map(Number)
  return new Date(Date.UTC(year, month - 1 - monthsBefore, 1)).toISOString().slice(0, 10)
}

/** This month, this month with the two before it, or this year; always until today. */
export function quickPeriod(kind: QuickPeriod, today: string): Period {
  const from = {
    month: monthStart(today, 0),
    quarter: monthStart(today, 2),
    year: `${today.slice(0, 4)}-01-01`,
  }
  return { from: from[kind], to: today }
}

export type PeriodErrorKey = 'dateMissing' | 'yearWrong' | 'endBeforeStart' | 'tooLong'
export type PeriodProblem = { field: keyof Period; key: PeriodErrorKey }

function dayProblem(day: string): PeriodErrorKey | undefined {
  if (day === '') return 'dateMissing'
  return /^(20\d\d|2100)-\d\d-\d\d$/.test(day) ? undefined : 'yearWrong'
}

/** The first thing that is wrong with these days, or undefined when they can be asked for. */
export function periodProblem({ from, to }: Period): PeriodProblem | undefined {
  const start = dayProblem(from)
  if (start) return { field: 'from', key: start }
  const end = dayProblem(to)
  if (end) return { field: 'to', key: end }
  if (to < from) return { field: 'to', key: 'endBeforeStart' }
  const tooLate = `${String(Number(from.slice(0, 4)) + MOST_YEARS)}${from.slice(4)}`
  return to >= tooLate ? { field: 'to', key: 'tooLong' } : undefined
}
