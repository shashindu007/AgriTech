import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { guidanceLanguage, useGuidanceList } from '../api/queries'
import { GuidanceFilterPanel } from '../components/GuidanceFilterPanel'
import { GuidancePager } from '../components/GuidancePager'
import { GuidanceTile } from '../components/GuidanceTile'
import { useGuidanceFilters } from '../hooks/useGuidanceFilters'
import styles from './GuidancePages.module.css'

/**
 * Farming guidance by crop, crop stage and topic (ATC-039). Only published guidance from
 * approved sources is listed, in the order of the work on a farm, each with its source and
 * date (ATC-040).
 */
export function GuidanceListPage() {
  const { t, i18n } = useTranslation('guidance')
  const { filters, setFilter, clearFilters, hasFilters } = useGuidanceFilters()

  // The page number belongs to one set of filters: new filters start again at page 1
  const filterKey = JSON.stringify(filters)
  const [paging, setPaging] = useState({ filterKey, page: 0 })
  if (paging.filterKey !== filterKey) {
    setPaging({ filterKey, page: 0 })
  }
  const page = paging.filterKey === filterKey ? paging.page : 0

  const list = useGuidanceList(page, filters, guidanceLanguage(i18n.language))

  return (
    <div className={styles.page}>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      <GuidanceFilterPanel
        filters={filters}
        onChange={setFilter}
        onClear={clearFilters}
        hasFilters={hasFilters}
      />
      <ListContent
        query={list}
        page={page}
        onPageChange={(next) => {
          setPaging({ filterKey, page: next })
          window.scrollTo({ top: 0 })
        }}
        hasFilters={hasFilters}
        onClearFilters={clearFilters}
      />
    </div>
  )
}

type ListContentProps = {
  query: ReturnType<typeof useGuidanceList>
  page: number
  onPageChange: (page: number) => void
  hasFilters: boolean
  onClearFilters: () => void
}

function ListContent({
  query,
  page,
  onPageChange,
  hasFilters,
  onClearFilters,
}: Readonly<ListContentProps>) {
  const { t } = useTranslation('guidance')

  if (query.isPending) {
    return (
      <p role="status" className={styles.loading}>
        {t('state.loading')}
      </p>
    )
  }

  if (query.isError) {
    const noAccess =
      query.error instanceof ApiError && (query.error.status === 401 || query.error.status === 403)
    return (
      <div className={styles.error}>
        <Alert tone="error" title={t(noAccess ? 'state.noAccessTitle' : 'state.errorTitle')}>
          {t(noAccess ? 'state.noAccessText' : 'state.errorText')}
        </Alert>
        {!noAccess && (
          <Button variant="secondary" onClick={() => void query.refetch()}>
            {t('state.retry')}
          </Button>
        )}
      </div>
    )
  }

  const items = query.data.items ?? []
  if (items.length === 0) {
    // "Nothing matches your filters" is different from "no guidance at all"
    return hasFilters ? (
      <EmptyState
        title={t('state.noMatchTitle')}
        text={t('state.noMatchText')}
        action={
          <Button variant="secondary" onClick={onClearFilters}>
            {t('filters.clear')}
          </Button>
        }
      />
    ) : (
      <EmptyState title={t('state.emptyTitle')} text={t('state.emptyText')} />
    )
  }

  return (
    <div className={styles.list} aria-busy={query.isPlaceholderData}>
      <Card>
        <ul className={styles.tiles} aria-label={t('list.label')}>
          {items.map((article) => (
            <GuidanceTile key={article.id} article={article} />
          ))}
        </ul>
      </Card>
      <GuidancePager page={page} totalPages={query.data.totalPages ?? 1} onChange={onPageChange} />
    </div>
  )
}
