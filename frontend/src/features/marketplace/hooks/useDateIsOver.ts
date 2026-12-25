import { todayInSriLanka } from '../../../lib/format'
import { useNow } from './useNow'

/** Whether this day ("2026-12-25") is over in Sri Lanka, also when the page stays open past midnight. */
export function useDateIsOver(date: string | null | undefined) {
  const today = todayInSriLanka(useNow())
  return Boolean(date) && String(date) < today
}
