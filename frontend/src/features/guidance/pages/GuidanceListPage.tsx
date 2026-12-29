import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Button, Card, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { guidanceLanguage, useGuidanceList } from '../api/queries'
import { GuidanceFilterPanel } from '../components/GuidanceFilterPanel'
import { GuidanceStatus } from '../components/GuidanceStatus'
import { GuidanceTile } from '../components/GuidanceTile'
import { OfficerAdvice } from '../components/OfficerAdvice'
import { useGuidanceFilters } from '../hooks/useGuidanceFilters'
import styles from './GuidancePages.module.css'

/**
 * Farming guidance by crop, crop stage and topic (ATC-039). Only published guidance from
 * approved sources is listed, in the order of the work on a farm, each with its source and
 * date (ATC-040). Under the list, a farmer who is not sure is sent to an officer (ATC-044). An
 * officer finds their own advice from here (ATC-041).
 */
export function GuidanceListPage() {
  const { t, i18n } = useTranslation('guidance')
  const officer = useSessionStore((state) => hasAnyRole(state.user, ['OFFICER']))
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
      {officer && (
        <Link to="/guidance/mine" className={styles.mine}>
          {t('mine.title')}
        </Link>
      )}
      <GuidanceFilterPanel
        filters={filters}
        onChange={setFilter}
        onClear={clearFilters}
        hasFilters={hasFilters}
      />
      <OldDataNotice queries={[list]} />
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
      <OfficerAdvice about="unsure" />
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

  if (!query.data || isNoAccess(query.error)) {
    return (
      <GuidanceStatus
        pending={query.isPending}
        error={query.error}
        onRetry={() => void query.refetch()}
      />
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
      <Pager
        page={page}
        totalPages={query.data.totalPages ?? 1}
        onChange={onPageChange}
        labels={{
          nav: t('pager.label'),
          previous: t('pager.previous'),
          next: t('pager.next'),
          status: t('pager.status', { page: page + 1, total: query.data.totalPages ?? 1 }),
        }}
      />
    </div>
  )
}
