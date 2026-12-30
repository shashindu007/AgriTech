import { useMemo } from 'react'
import { useSearchParams } from 'react-router'
import { readId, readPage, setOrDelete } from '../../../lib/addressValues'
import { isMoney } from '../../../lib/money'

/** The address keys of the filters, the same names the server uses. */
const FILTER_NAMES = [
  'categoryId',
  'cropId',
  'districtId',
  'minPrice',
  'maxPrice',
  'inStock',
] as const
export type SupplyFilterName = (typeof FILTER_NAMES)[number]

/** Only the filters that are in use */
export type SupplyFilters = {
  categoryId?: number
  cropId?: number
  districtId?: number
  minPrice?: string
  maxPrice?: string
  inStock?: 'true'
}

const readMoney = (value: string | null) => (value && isMoney(value) ? value : undefined)

/** Reads the filters from the page address. A value that is not valid is left out. */
export function readSupplyFilters(params: URLSearchParams): SupplyFilters {
  const filters: SupplyFilters = {
    categoryId: readId(params.get('categoryId')),
    cropId: readId(params.get('cropId')),
    districtId: readId(params.get('districtId')),
    minPrice: readMoney(params.get('minPrice')),
    maxPrice: readMoney(params.get('maxPrice')),
    inStock: params.get('inStock') === 'true' ? 'true' : undefined,
  }
  return Object.fromEntries(
    Object.entries(filters).filter(([, value]) => value !== undefined),
  ) as SupplyFilters
}

/**
 * What the Farm supplies page shows (ATC-080), kept in the page address, for example
 * /supplies?cropId=3&inStock=true&page=2. A reload or a shared link shows the same products. A filter
 * replaces the address, so the Back button does not go through every filter one by one.
 */
export function useSupplyAddress() {
  const [params, setParams] = useSearchParams()
  const filters = useMemo(() => readSupplyFilters(params), [params])

  /** Every change except the page starts again at the first page. */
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
    filters,
    page: readPage(params.get('page')),
    setPage: (page: number) =>
      change((next) => setOrDelete(next, 'page', page > 0 ? String(page + 1) : ''), false),
    setFilter: (name: SupplyFilterName, value: string) =>
      change((next) => setOrDelete(next, name, value), true),
    clearFilters: () => change((next) => FILTER_NAMES.forEach((name) => next.delete(name)), true),
  }
}
