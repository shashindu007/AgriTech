import { useSearchParams } from 'react-router'
import { readPage } from './addressValues'

/**
 * What a list by status shows, kept in the page address, for example
 * /market/orders?status=COMPLETED&page=2, so a reload and the back button show the same.
 *
 * @param statuses the statuses that can be chosen; any other one in the address is ignored
 */
export function useStatusAddress<Status extends string>(statuses: readonly Status[]) {
  const [params, setParams] = useSearchParams()
  const status = statuses.find((each) => each === params.get('status'))

  const show = (nextStatus: Status | undefined, page: number) =>
    setParams({
      ...(nextStatus && { status: nextStatus }),
      ...(page > 0 && { page: String(page + 1) }),
    })

  return {
    /** Undefined for all of them */
    status,
    page: readPage(params.get('page')),
    /** Another status starts at its first page */
    setStatus: (next: Status | undefined) => show(next, 0),
    setPage: (page: number) => show(status, page),
  }
}
