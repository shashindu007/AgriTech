import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { useSupplySearch } from '../api/supplies'
import styles from '../components/Products.module.css'
import { SupplyCard } from '../components/SupplyCard'
import { SupplyFilterPanel } from '../components/SupplyFilterPanel'
import { useSupplyAddress } from '../hooks/useSupplyAddress'

/**
 * Farm supplies: farmers find products of verified dealers by category, crop, district, price and
 * availability (ATC-080). The filters are kept in the page address, so a reload, a shared link and
 * the back button show the same results. The server checks the role on every request.
 */
export function SuppliesPage() {
  const { t } = useTranslation('inputshop')
  const { filters, page, setPage, setFilter, clearFilters } = useSupplyAddress()
  const search = useSupplySearch(filters, page)
  const isFarmer = hasAnyRole(
    useSessionStore((session) => session.user),
    ['FARMER'],
  )

  const showPage = (next: number) => {
    setPage(next)
    window.scrollTo({ top: 0 })
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('supplies.title')} subtitle={t('supplies.intro')} />
      {isFarmer && (
        <Link to="/supplies/orders" className={styles.shopLink}>
          {t('supplies.myOrders')}
        </Link>
      )}
      <Card>
        <SupplyFilterPanel filters={filters} onChange={setFilter} onClear={clearFilters} />
      </Card>
      <OldDataNotice queries={[search]} />
      {results()}
    </div>
  )

  function results() {
    const { data, error } = search
    if (error && (!data || isNoAccess(error))) {
      return (
        <Alert tone="error" title={t('supplies.loadErrorTitle')}>
          <p>{t('page.loadErrorText')}</p>
          <Button variant="secondary" onClick={() => void search.refetch()}>
            {t('page.retry')}
          </Button>
        </Alert>
      )
    }
    if (!data) return <p role="status">{t('supplies.loading')}</p>

    const { items = [], totalItems = 0, totalPages = 0 } = data
    if (totalItems === 0) {
      return Object.keys(filters).length > 0 ? (
        <EmptyState
          title={t('supplies.noMatchTitle')}
          text={t('supplies.noMatchText')}
          action={
            <Button variant="secondary" onClick={clearFilters}>
              {t('filters.clear')}
            </Button>
          }
        />
      ) : (
        <EmptyState title={t('supplies.emptyTitle')} text={t('supplies.emptyText')} />
      )
    }
    if (items.length === 0) {
      // An old link to a page that is not there any more
      return (
        <EmptyState
          title={t('supplies.noPageTitle')}
          action={
            <Button variant="secondary" onClick={() => showPage(0)}>
              {t('supplies.firstPage')}
            </Button>
          }
        />
      )
    }
    return (
      <div className={styles.products} aria-busy={search.isPlaceholderData}>
        <p role="status" className={styles.count}>
          {t('supplies.found', { count: totalItems })}
        </p>
        <ul className={styles.list} aria-label={t('supplies.results')}>
          {items.map((product) => (
            <li key={product.id}>
              <SupplyCard product={product} />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={showPage}
          labels={{
            nav: t('supplies.pager.label'),
            previous: t('supplies.pager.previous'),
            next: t('supplies.pager.next'),
            status: t('supplies.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </div>
    )
  }
}
