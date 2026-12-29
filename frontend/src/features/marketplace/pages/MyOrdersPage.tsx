import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Button, Chip, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { useMyOrders, type MyOrders, type OrderStatus } from '../api/queries'
import { isNoAccess } from '../../../lib/queryProblems'
import { OrderCard } from '../components/OrderCard'
import { OrdersError } from '../components/OrdersError'
import { ORDER_STATUSES, useOrdersAddress } from '../hooks/useOrdersAddress'
import styles from './MyOrdersPage.module.css'

/**
 * My orders (ATC-070): what the signed-in farmer sold and what the signed-in buyer bought, by status.
 * The server shows everybody only their own orders.
 */
export function MyOrdersPage() {
  const { t } = useTranslation('marketplace')
  return (
    <div className={styles.page}>
      <Link to="/market" className={styles.back}>
        {t('page.back')}
      </Link>
      <PageHeader title={t('orders.title')} subtitle={t('orders.intro')} />
      <Orders />
    </div>
  )
}

function Orders() {
  const { t } = useTranslation('marketplace')
  const { status, page, setStatus, setPage } = useOrdersAddress()
  const { data, error, refetch, isPlaceholderData } = useMyOrders(status, page)

  if (error && (!data || isNoAccess(error))) {
    return <OrdersError error={error} onRetry={() => void refetch()} />
  }
  if (!data) return <p role="status">{t('page.loading')}</p>

  const count = (each: OrderStatus) => data.counts?.find((item) => item.status === each)?.count ?? 0
  const all = ORDER_STATUSES.reduce((sum, each) => sum + count(each), 0)
  if (all === 0) {
    return (
      <EmptyState
        title={t('orders.emptyTitle')}
        text={t('orders.emptyText')}
        action={<Link to="/market">{t('orders.goToMarket')}</Link>}
      />
    )
  }

  const chip = (each: OrderStatus | undefined, name: string, amount: number) => (
    <Chip key={name} selected={each === status} onClick={() => setStatus(each)}>
      {t('orders.statusCount', { status: name, count: amount })}
    </Chip>
  )
  return (
    <>
      <div className={styles.statuses} role="group" aria-label={t('orders.statusLabel')}>
        {chip(undefined, t('orders.all'), all)}
        {ORDER_STATUSES.map((each) => chip(each, t(`orders.status.${each}`), count(each)))}
      </div>
      {/* When only a reload fails, the orders stay, but the user knows they may be old */}
      {error && (
        <OrdersError
          error={error}
          oldDataText={t('orders.reloadError')}
          onRetry={() => void refetch()}
        />
      )}
      {/* The earlier answer is about another status or page */}
      {isPlaceholderData ? <p role="status">{t('page.loading')}</p> : orders(data)}
    </>
  )

  function showPage(next: number) {
    setPage(next)
    window.scrollTo({ top: 0 })
  }

  function orders({ items = [], totalItems, totalPages = 0 }: MyOrders) {
    if (totalItems === 0) return <EmptyState title={t('orders.noneTitle')} />
    if (items.length === 0) {
      // An old link, or the last order of the last page has another status now
      return (
        <EmptyState
          title={t('search.noPageTitle')}
          action={
            <Button variant="secondary" onClick={() => showPage(0)}>
              {t('search.firstPage')}
            </Button>
          }
        />
      )
    }
    return (
      <>
        <ul className={styles.list} aria-label={t('orders.title')}>
          {items.map((order) => (
            <li key={order.id}>
              <OrderCard order={order} />
            </li>
          ))}
        </ul>
        <Pager
          page={page}
          totalPages={totalPages}
          onChange={showPage}
          labels={{
            nav: t('orders.pages'),
            previous: t('search.pager.previous'),
            next: t('search.pager.next'),
            status: t('search.pager.status', { page: page + 1, total: totalPages }),
          }}
        />
      </>
    )
  }
}
