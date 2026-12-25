import { todayInSriLanka } from '../../../lib/format'

/** Whether an offer that was open is over by now. The server decides; this is only for the screen. */
export function isOver(offer: { expiresAt?: string }, now: Date): boolean {
  return now.getTime() > Date.parse(offer.expiresAt ?? '')
}

/** Whether today is the last day of an open offer, in Sri Lanka. */
export function endsToday(offer: { expiresAt?: string }, now: Date): boolean {
  return (
    offer.expiresAt !== undefined &&
    !isOver(offer, now) &&
    todayInSriLanka(new Date(offer.expiresAt)) === todayInSriLanka(now)
  )
}
