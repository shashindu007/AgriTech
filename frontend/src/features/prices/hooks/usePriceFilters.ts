import { useCallback, useMemo } from 'react'
import { useSearchParams } from 'react-router'
import type { PriceFilters, PriceType } from '../api/queries'

export const PRICE_TYPES = [
  'WHOLESALE',
  'RETAIL',
  'PRODUCER',
] as const satisfies readonly PriceType[]

/** The address keys of the filters, the same names the server uses. */
export const FILTER_NAMES = ['cropId', 'marketId', 'priceType', 'from', 'to'] as const
export type FilterName = (typeof FILTER_NAMES)[number]

/** A database ID: a whole number from 1. Anything else is ignored. */
function readId(value: string | null): number | undefined {
  if (value === null || !/^\d{1,9}$/.test(value)) {
    return undefined
  }
  const id = Number(value)
  return id >= 1 ? id : undefined
}

/** A real calendar day like "2026-11-01". "2026-13-01" or "1 Nov" are ignored. */
function readDate(value: string | null): string | undefined {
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

function readPriceType(value: string | null): PriceType | undefined {
  return PRICE_TYPES.find((type) => type === value)
}

/**
 * Reads the filters from the page address. A value that is not valid is left out, so a
 * broken or old link still shows prices instead of an error.
 */
export function readPriceFilters(params: URLSearchParams): PriceFilters {
  const filters: PriceFilters = {
    cropId: readId(params.get('cropId')),
    marketId: readId(params.get('marketId')),
    priceType: readPriceType(params.get('priceType')),
    from: readDate(params.get('from')),
    to: readDate(params.get('to')),
  }
  // Leave out empty filters, so the cache key and the request stay short
  return Object.fromEntries(
    Object.entries(filters).filter(([, value]) => value !== undefined),
  ) as PriceFilters
}

/** True when the date range ends before it starts, so no price could ever match. */
export function datesBackwards({ from, to }: PriceFilters): boolean {
  // Calendar days in the same "yyyy-mm-dd" form sort correctly as text
  return from !== undefined && to !== undefined && from > to
}

/**
 * The price filters (ATC-048), kept in the page address (for example
 * /prices?cropId=3&from=2026-11-01). A reload or a shared link shows the same prices.
 * Changes replace the address instead of adding to the history, so typing a date does not
 * fill the Back button with one step per key.
 */
export function usePriceFilters() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = useMemo(() => readPriceFilters(searchParams), [searchParams])

  const setFilter = useCallback(
    (name: FilterName, value: string) => {
      setSearchParams(
        (current) => {
          const next = new URLSearchParams(current)
          if (value) {
            next.set(name, value)
          } else {
            next.delete(name)
          }
          return next
        },
        { replace: true },
      )
    },
    [setSearchParams],
  )

  const clearFilters = useCallback(() => {
    setSearchParams(
      (current) => {
        const next = new URLSearchParams(current)
        FILTER_NAMES.forEach((name) => next.delete(name))
        return next
      },
      { replace: true },
    )
  }, [setSearchParams])

  return {
    filters,
    setFilter,
    clearFilters,
    hasFilters: Object.keys(filters).length > 0,
    datesBackwards: datesBackwards(filters),
  }
}
