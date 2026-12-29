import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { usePriceFilterOptions, useReferencePrices } from '../api/queries'
import { groupByReportDate } from '../components/groupByReportDate'
import { LastUpdated } from '../components/LastUpdated'
import { PriceDateGroup } from '../components/PriceDateGroup'
import { PriceFilterPanel } from '../components/PriceFilterPanel'
import { PriceTrendCard } from '../components/PriceTrendCard'
import { PriceListSkeleton } from '../components/PriceListSkeleton'
import { unknownFilters, usePriceFilters } from '../hooks/usePriceFilters'
import styles from './ReferencePricesPage.module.css'

/**
 * Reference price list (ATC-047) with filters (ATC-048). Every price shows its source, how
 * often that source updates and the report date, and the page says when prices were last
 * updated (ATC-050): these are reference prices, not offers and not live prices. The link to the
 * farmer's price alerts (ATC-052) takes the filters along, so a new alert starts with them.
 */
export function ReferencePricesPage() {
  const { t } = useTranslation('prices')
  const { search } = useLocation()
  const isFarmer = useSessionStore((state) => hasAnyRole(state.user, ['FARMER']))
  const { filters, setFilter, removeFilters, clearFilters, hasFilters, datesBackwards } =
    usePriceFilters()

  // The page number belongs to one set of filters. When the filters change, for any reason
  // (a filter, "Clear filters", the menu link), the list starts again at page 1, so a short
  // filtered list is never shown as an empty page 5. The new filters are saved at once, so
  // going back to earlier filters does not bring back their old page.
  const filterKey = JSON.stringify(filters)
  const [paging, setPaging] = useState({ filterKey, page: 0 })
  if (paging.filterKey !== filterKey) {
    setPaging({ filterKey, page: 0 })
  }
  const page = paging.filterKey === filterKey ? paging.page : 0

  // A crop or market that is not in the filter lists (an old or edited link) is removed, so
  // the drop-downs and the list always agree. Same query as the filter panel, so no extra request.
  const options = usePriceFilterOptions()
  useEffect(() => {
    if (!options.data) {
      return
    }
    const unknown = unknownFilters(filters, options.data)
    if (unknown.length > 0) {
      removeFilters(unknown)
    }
  }, [options.data, filters, removeFilters])

  const prices = useReferencePrices(page, filters, !datesBackwards)

  return (
    <div className={styles.page}>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      {isFarmer && (
        <Link to={{ pathname: '/prices/alerts', search }} className={styles.link}>
          {t('page.title', { ns: 'priceAlerts' })}
        </Link>
      )}
      <PriceFilterPanel
        filters={filters}
        onChange={setFilter}
        onClear={clearFilters}
        hasFilters={hasFilters}
        datesBackwards={datesBackwards}
      />
      <PriceTrendCard filters={filters} datesBackwards={datesBackwards} />
      <OldDataNotice queries={[prices]} />
      <PricesContent
        query={prices}
        onRetry={() => void prices.refetch()}
        page={page}
        onPageChange={(next) => setPaging({ filterKey, page: next })}
        hasFilters={hasFilters}
        onClearFilters={clearFilters}
        datesBackwards={datesBackwards}
      />
    </div>
  )
}

type PricesContentProps = {
  query: ReturnType<typeof useReferencePrices>
  onRetry: () => void
  page: number
  onPageChange: (page: number) => void
  hasFilters: boolean
  onClearFilters: () => void
  datesBackwards: boolean
}

function PricesContent({
  query,
  onRetry,
  page,
  onPageChange,
  hasFilters,
  onClearFilters,
  datesBackwards,
}: Readonly<PricesContentProps>) {
  const { t } = useTranslation('prices')

  // No request is sent for dates the wrong way round: the server would only say "bad request"
  if (datesBackwards) {
    return (
      <Alert tone="warning" title={t('state.datesTitle')}>
        {t('state.datesText')}
      </Alert>
    )
  }

  if (query.isPending) {
    return <PriceListSkeleton />
  }

  const noAccess = isNoAccess(query.error)
  if (!query.data || noAccess) {
    return (
      <div className={styles.error}>
        <Alert tone="error" title={t(noAccess ? 'state.noAccessTitle' : 'state.errorTitle')}>
          {t(noAccess ? 'state.noAccessText' : 'state.errorText')}
        </Alert>
        {!noAccess && (
          <Button variant="secondary" onClick={onRetry}>
            {t('state.retry')}
          </Button>
        )}
      </div>
    )
  }

  const items = query.data.items ?? []
  if (items.length === 0) {
    // "Nothing matches your filters" is different from "no prices at all"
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
      <LastUpdated at={query.data.lastUpdatedAt} />
      {groupByReportDate(items).map((group) => (
        <PriceDateGroup key={group.reportDate} group={group} />
      ))}
      <Pager
        page={page}
        totalPages={query.data.totalPages ?? 1}
        onChange={(next) => {
          onPageChange(next)
          window.scrollTo({ top: 0 })
        }}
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
