// Money and dates look the same in every language (docs/rules/frontend.md), so these use fixed
// formats instead of the user's language.

const wholeRupees = new Intl.NumberFormat('en-LK', { maximumFractionDigits: 0 })
const rupeesAndCents = new Intl.NumberFormat('en-LK', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})

/** Rupees with thousands separators: 1250 -> "Rs 1,250", 380.5 -> "Rs 380.50". */
export function formatRupees(amount: number): string {
  return `Rs ${formatAmount(amount)}`
}

/** The number only, without "Rs": 1250 -> "1,250", 380.5 -> "380.50". */
export function formatAmount(amount: number): string {
  return Number.isInteger(amount) ? wholeRupees.format(amount) : rupeesAndCents.format(amount)
}

const shortDate = new Intl.DateTimeFormat('en-GB', {
  weekday: 'short',
  day: 'numeric',
  month: 'short',
})

/**
 * A report date from the server ("2026-10-14") as "Wed 14 Oct", like the Home prices card.
 * The date is read as a calendar day, so the time zone can never move it to another day.
 */
export function formatReportDate(isoDate: string): string {
  const [year, month, day] = isoDate.split('-').map(Number)
  return shortDate.format(new Date(year, month - 1, day)).replace(',', '')
}
