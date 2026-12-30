// Reads values from the page address. A value that is not valid is ignored, so a broken or old
// link still shows a page instead of an error.

/** A database ID: a whole number from 1. */
export function readId(value: string | null): number | undefined {
  if (value === null || !/^\d{1,9}$/.test(value)) {
    return undefined
  }
  const id = Number(value)
  return id >= 1 ? id : undefined
}

/** A real calendar day like "2026-11-01". "2026-13-01" or "1 Nov" are ignored. */
export function readDate(value: string | null): string | undefined {
  const match = value === null ? null : /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) {
    return undefined
  }
  const [year, month, day] = match.slice(1).map(Number)
  const date = new Date(year, month - 1, day)
  const real =
    date.getFullYear() === year && date.getMonth() === month - 1 && date.getDate() === day
  return real ? (value ?? undefined) : undefined
}

/** The page of the address counts from 1, the server from 0. Anything else is the first page. */
export function readPage(value: string | null): number {
  return value && /^[1-9]\d{0,5}$/.test(value) ? Number(value) - 1 : 0
}

/** An empty value takes the name out of the address. */
export function setOrDelete(params: URLSearchParams, name: string, value: string) {
  if (value) {
    params.set(name, value)
  } else {
    params.delete(name)
  }
}
