import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Button, Card, Chip, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { isNoAccess } from '../../../lib/queryProblems'
import { useStatusAddress } from '../../../lib/useStatusAddress'
import {
  INPUT_ORDER_STATUSES,
  useReceivedOrders,
  type InputOrderStatus,
  type ReceivedOrder,
  type ReceivedOrders,
} from '../api/receivedOrders'
import styles from '../components/Products.module.css'
import { ReceivedOrderBadge, ReceivedOrderFacts } from '../components/ReceivedOrderFacts'
import { ReceivedOrdersError } from '../components/ReceivedOrdersError'

/** The orders and enquiries the signed-in dealer received, by status (ATC-083). */
export function ReceivedOrdersPage() {
  const { t } = useTranslation('dealerOrders')
  return (
    <div className={styles.page}>
      <Link to="/shop" className={styles.shopLink}>
        {t('list.back')}
      </Link>
      <PageHeader title={t('list.title')} subtitle={t('list.intro')} />
      <Orders />
    </div>
  )
}

function Orders() {
  const { t } = useTranslation('dealerOrders')
  const { status, page, setStatus, setPage } = useStatusAddress(INPUT_ORDER_STATUSES)
  const found = useReceivedOrders(status, page)
  const { data, error } = found

  if (error && (!data || isNoAccess(error))) {
    return <ReceivedOrdersError error={error} onRetry={() => void found.refetch()} />
  }
  if (!data) return <p role="status">{t('list.loading')}</p>

  const count = (each: InputOrderStatus) =>
    data.counts?.find((item) => item.status === each)?.count ?? 0
  const all = INPUT_ORDER_STATUSES.reduce((sum, each) => sum + count(each), 0)
  if (all === 0) {
    return (
      <>
        <OldDataNotice queries={[found]} />
        <EmptyState title={t('list.emptyTitle')} text={t('list.emptyText')} />
      </>
    )
  }

  const chip = (each: InputOrderStatus | undefined, name: string, amount: number) => (
    <Chip key={name} selected={each === status} onClick={() => setStatus(each)}>
      {t('list.statusCount', { status: name, count: amount })}
    </Chip>
  )
  return (
    <>
      <div className={styles.buttons} role="group" aria-label={t('list.statusLabel')}>
        {chip(undefined, t('list.all'), all)}
        {INPUT_ORDER_STATUSES.map((each) => chip(each, t(`status.${each}`), count(each)))}
      </div>
      <OldDataNotice queries={[found]} />
      {/* The earlier answer is about another status or page */}
      {found.isPlaceholderData ? <p role="status">{t('list.loading')}</p> : orders(data)}
    </>
  )

  function showPage(next: number) {
    setPage(next)
    window.scrollTo({ top: 0 })
  }

  function orders({ items = [], totalItems, totalPages = 0 }: ReceivedOrders) {
    if (totalItems === 0) return <EmptyState title={t('list.noneTitle')} />
    if (items.length === 0) {
      // An old link, or the last order of the last page has another status now
      return (
        <EmptyState
          title={t('list.noPageTitle')}
          action={
            <Button variant="secondary" onClick={() => showPage(0)}>
              {t('list.firstPage')}
            </Button>
          }
        />
      )
    }
    return (
      <>
        <ul className={styles.list} aria-label={t('list.title')}>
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
            nav: t('list.pages'),
            previous: t('list.previous'),
            next: t('list.next'),
            status: t('list.pageStatus', { page: page + 1, total: totalPages }),
          }}
        />
      </>
    )
  }
}

function OrderCard({ order }: Readonly<{ order: ReceivedOrder }>) {
  const { t } = useTranslation('dealerOrders')
  const title = t(`order.title.${order.kind ?? 'ORDER'}`, { id: order.id })
  return (
    <Card
      title={title}
      className={styles.card}
      action={<ReceivedOrderBadge status={order.status} />}
    >
      <ReceivedOrderFacts order={order} />
      <Link
        to={`/shop/orders/${String(order.id)}`}
        className={styles.shopLink}
        aria-label={t('order.openFor', { title })}
      >
        {t('order.open')}
      </Link>
    </Card>
  )
}
