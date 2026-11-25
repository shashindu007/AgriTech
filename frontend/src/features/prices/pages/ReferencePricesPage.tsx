import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, EmptyState, PageHeader } from '../../../components/ui'
import { useReferencePrices } from '../api/queries'
import { groupByReportDate } from '../components/groupByReportDate'
import { PriceDateGroup } from '../components/PriceDateGroup'
import { PriceListSkeleton } from '../components/PriceListSkeleton'
import { PricePager } from '../components/PricePager'
import styles from './ReferencePricesPage.module.css'

/**
 * Reference price list (ATC-047). Every price shows its source and report date, and the page
 * says clearly that these are reference prices, not offers and not live prices.
 */
export function ReferencePricesPage() {
  const { t } = useTranslation('prices')
  const [page, setPage] = useState(0)
  const prices = useReferencePrices(page)

  return (
    <div className={styles.page}>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      <PricesContent
        query={prices}
        onRetry={() => void prices.refetch()}
        page={page}
        onPageChange={setPage}
      />
    </div>
  )
}

type PricesContentProps = {
  query: ReturnType<typeof useReferencePrices>
  onRetry: () => void
  page: number
  onPageChange: (page: number) => void
}

function PricesContent({ query, onRetry, page, onPageChange }: Readonly<PricesContentProps>) {
  const { t } = useTranslation('prices')

  if (query.isPending) {
    return <PriceListSkeleton />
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
          <Button variant="secondary" onClick={onRetry}>
            {t('state.retry')}
          </Button>
        )}
      </div>
    )
  }

  const items = query.data.items ?? []
  if (items.length === 0) {
    return <EmptyState title={t('state.emptyTitle')} text={t('state.emptyText')} />
  }

  return (
    <div className={styles.list} aria-busy={query.isPlaceholderData}>
      {groupByReportDate(items).map((group) => (
        <PriceDateGroup key={group.reportDate} group={group} />
      ))}
      <PricePager
        page={page}
        totalPages={query.data.totalPages ?? 1}
        onChange={(next) => {
          onPageChange(next)
          window.scrollTo({ top: 0 })
        }}
      />
    </div>
  )
}
