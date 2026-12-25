import { useEffect, useState } from 'react'

const HALF_A_MINUTE = 30_000

/** The current time, new every half minute, so an open page sees when the time of an offer is over. */
export function useNow(): Date {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const timer = setInterval(() => setNow(new Date()), HALF_A_MINUTE)
    return () => clearInterval(timer)
  }, [])
  return now
}
