import type { UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Navigate } from 'react-router'
import { Alert, Button, EmptyState, Pager } from '../../../components/ui'
import type { PageOf } from '../api/moderationQueries'
import styles from './Verification.module.css'

type ModerationListProps<T> = {
  query: UseQueryResult<PageOf<T>>
  page: number
  /** The address of another page of this list, such as ?tab=HANDLED&page=2 */
  addressOf: (page: number) => string
  onPage: (page: number) => void
  empty: string
  itemKey: (item: T) => number
  children: (item: T) => ReactNode
}

/** One page of cards with the loading, error and empty states. */
export function ModerationList<T>({
  query,
  page,
  addressOf,
  onPage,
  empty,
  itemKey,
  children,
}: Readonly<ModerationListProps<T>>) {
  const { t } = useTranslation('admin')
  // The earlier answer is about another page
  if (query.isPending || query.isPlaceholderData) {
    return <p role="status">{t('moderation.loading')}</p>
  }
  if (query.isError) {
    return (
      <Alert tone="error">
        {t('moderation.loadError')}{' '}
        <Button variant="secondary" onClick={() => void query.refetch()}>
          {t('moderation.tryAgain')}
        </Button>
      </Alert>
    )
  }

  const { items = [], totalPages = 0 } = query.data
  // This page is gone, for example after its last case was handled: show the last one there is
  if (items.length === 0 && page > 0) {
    const lastPage = Math.max(Math.min(totalPages, page) - 1, 0)
    return <Navigate replace to={{ search: addressOf(lastPage) }} />
  }
  if (items.length === 0) return <EmptyState title={empty} />

  return (
    <>
      <ul className={styles.list} aria-label={t('moderation.list')}>
        {items.map((item) => (
          <li key={itemKey(item)}>{children(item)}</li>
        ))}
      </ul>
      <Pager
        page={page}
        totalPages={totalPages}
        onChange={(next) => {
          onPage(next)
          window.scrollTo({ top: 0 })
        }}
        labels={{
          nav: t('moderation.pages'),
          previous: t('dataStatus.pager.previous'),
          next: t('dataStatus.pager.next'),
          status: t('dataStatus.pager.status', { page: page + 1, total: totalPages }),
        }}
      />
    </>
  )
}
