import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert } from '../../../components/ui'

type ListStateProps<T> = {
  query: { data: T[] | undefined; isPending: boolean; isError: boolean }
  /** Shown when the list has no rows */
  empty: ReactNode
  children: (rows: T[]) => ReactNode
}

/** Shows "loading", an error or the empty state; otherwise the rows. */
export function ListState<T>({ query, empty, children }: ListStateProps<T>) {
  const { t } = useTranslation('admin')
  if (query.isPending) {
    return <p role="status">{t('masterLists.loading')}</p>
  }
  if (query.isError || !query.data) {
    return <Alert tone="error">{t('masterLists.loadError')}</Alert>
  }
  if (query.data.length === 0) {
    return empty
  }
  return children(query.data)
}

/** Shown above a list when an activate or deactivate did not save. */
export function ActionError({ show }: { show: boolean }) {
  const { t } = useTranslation('admin')
  return show ? <Alert tone="error">{t('masterLists.actionError')}</Alert> : null
}
