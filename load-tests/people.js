// Signing in, and small choices a person makes: which crop, how long to read.
import http from 'k6/http'
import { sleep } from 'k6'

/** Signs in the made-up people of seed.sql. @returns their access tokens, which work for 15 minutes */
export function signInAll(address, kind, count, password) {
  return Array.from({ length: count }, (_, index) => {
    const email = `load-${kind}-${index + 1}@example.com`
    const answer = http.post(
      `${address}/api/accounts/sign-in`,
      JSON.stringify({ email, password }),
      { headers: { 'Content-Type': 'application/json' }, tags: { name: 'Sign in' } },
    )
    if (answer.status !== 200) throw new Error(`${email} could not sign in: ${answer.status}`)
    return answer.json('accessToken')
  })
}

export const oneOf = (list) => list[Math.floor(Math.random() * list.length)]

/** Reads the page for 1 to 3 seconds */
export const read = () => sleep(1 + Math.random() * 2)

/** People come one after the other, not all in the same millisecond */
export const arrive = () => sleep(Math.random() * 15)

/** "cropId=3&sort=SOONEST" (k6 has no URLSearchParams) */
export const search = (values) =>
  Object.entries(values)
    .map(([key, value]) => `${key}=${encodeURIComponent(value)}`)
    .join('&')

const DAY = 24 * 60 * 60 * 1000

/** A day as the server needs it (2026-12-28); 3 is in three days */
export const dayFromToday = (days) => new Date(Date.now() + days * DAY).toISOString().slice(0, 10)
