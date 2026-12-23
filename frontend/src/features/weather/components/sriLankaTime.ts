// Date and time fields (<input type="datetime-local">) have no time zone. Warnings are typed and
// shown in Sri Lanka time, also when the administrator's computer is in another zone (ATC-035).

/** Sri Lanka has had one fixed offset, without summer time, since 2006. */
const OFFSET = '+05:30'
const OFFSET_MS = 5.5 * 60 * 60 * 1000

/** False for a time that does not exist. A browser accepts a year with 5 digits, such as 20262. */
export function isDateTime(typed: string): boolean {
  return !Number.isNaN(new Date(`${typed}${OFFSET}`).getTime())
}

/** "2026-12-22T10:00" typed in Sri Lanka time -> "2026-12-22T04:30:00.000Z" for the server. */
export function toInstant(typed: string): string {
  return new Date(`${typed}${OFFSET}`).toISOString()
}

/** "2026-12-22T04:30:00Z" from the server -> "2026-12-22T10:00" for the field. */
export function toFieldValue(instant: string | undefined): string {
  if (!instant) {
    return ''
  }
  return new Date(new Date(instant).getTime() + OFFSET_MS).toISOString().slice(0, 16)
}
