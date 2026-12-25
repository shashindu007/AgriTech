import { useMemo } from 'react'
import { useSearchParams } from 'react-router'
import { readDate, readId } from '../../../lib/addressValues'
import { isQuantity } from '../../../lib/quantity'

/** The longest text the server accepts */
export const MAX_SEARCH = 100

export const LISTING_KINDS = ['HARVESTED', 'PLANNED'] as const
export const LISTING_SORTS = ['NEWEST', 'SOONEST'] as const
export type ListingSort = (typeof LISTING_SORTS)[number]

/** The address keys of the filters, the same names the server uses. */
export const FILTER_NAMES = ['cropId', 'districtId', 'grade', 'kind', 'minKg', 'readyBy'] as const
export type FilterName = (typeof FILTER_NAMES)[number]

/** Only the filters that are in use */
export type ListingFilters = {
  cropId?: number
  districtId?: number
  grade?: string
  kind?: (typeof LISTING_KINDS)[number]
  minKg?: string
  readyBy?: string
}

/** Reads the filters from the page address. A value that is not valid is left out. */
export function readListingFilters(params: URLSearchParams): ListingFilters {
  const grade = params.get('grade')?.trim()
  const minKg = params.get('minKg')
  const filters: ListingFilters = {
    cropId: readId(params.get('cropId')),
    districtId: readId(params.get('districtId')),
    grade: grade && /^\P{Cc}{1,10}$/u.test(grade) ? grade : undefined,
    kind: LISTING_KINDS.find((kind) => kind === params.get('kind')),
    minKg: minKg && isQuantity(minKg) ? minKg : undefined,
    readyBy: readDate(params.get('readyBy')),
  }
  return Object.fromEntries(
    Object.entries(filters).filter(([, value]) => value !== undefined),
  ) as ListingFilters
}

/** The page of the address counts from 1, the server from 0. Anything else is the first page. */
export function readPage(value: string | null) {
  return value && /^[1-9]\d{0,5}$/.test(value) ? Number(value) - 1 : 0
}

/**
 * What the Market page shows (ATC-057, ATC-058), kept in the page address, for example
 * /market?q=beans&districtId=4&sort=SOONEST&page=2. A reload or a shared link shows the same
 * produce. Every change except the page starts again at the first page. A filter replaces the
 * address, so the Back button does not go through every filter one by one.
 */
export function useMarketAddress() {
  const [params, setParams] = useSearchParams()
  const filters = useMemo(() => readListingFilters(params), [params])

  const change = (edit: (next: URLSearchParams) => void, replace: boolean) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current)
        next.delete('page')
        edit(next)
        return next
      },
      { replace },
    )

  return {
    text: (params.get('q') ?? '').trim().slice(0, MAX_SEARCH),
    filters,
    sort: LISTING_SORTS.find((sort) => sort === params.get('sort')) ?? 'NEWEST',
    page: readPage(params.get('page')),
    setText: (text: string) => change((next) => setOrDelete(next, 'q', text), false),
    setPage: (page: number) =>
      change((next) => setOrDelete(next, 'page', page > 0 ? String(page + 1) : ''), false),
    setFilter: (name: FilterName, value: string) =>
      change((next) => setOrDelete(next, name, value), true),
    setSort: (sort: ListingSort) =>
      change((next) => setOrDelete(next, 'sort', sort === 'NEWEST' ? '' : sort), true),
    clearFilters: () => change((next) => FILTER_NAMES.forEach((name) => next.delete(name)), true),
  }
}

function setOrDelete(params: URLSearchParams, name: string, value: string) {
  if (value) {
    params.set(name, value)
  } else {
    params.delete(name)
  }
}
