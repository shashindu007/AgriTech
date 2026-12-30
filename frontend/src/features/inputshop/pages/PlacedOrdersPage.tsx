import { useTranslation } from 'react-i18next'
import { Link, useSearchParams } from 'react-router'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Button, Card, EmptyState, PageHeader, Pager } from '../../../components/ui'
import { readPage } from '../../../lib/addressValues'
import { isNoAccess } from '../../../lib/queryProblems'
import { usePlacedOrders, type PlacedOrder } from '../api/placedOrders'
import { PlacedOrdersError } from '../components/PlacedOrdersError'
import styles from '../components/Products.module.css'
import { ReceivedOrderBadge, ReceivedOrderFacts } from '../components/ReceivedOrderFacts'

/** The orders and enquiries the signed-in farmer sent to dealers (ATC-082). */
export function PlacedOrdersPage() {
  const { t } = useTranslation('supplyOrders')
  return (
    <div className={styles.page}>
      <Link to="/supplies" className={styles.shopLink}>
        {t('list.back')}
      </Link>
      <PageHeader title={t('list.title')} subtitle={t('list.intro')} />
      <Orders />
    </div>
  )
}

function Orders() {
  const { t } = useTranslation('supplyOrders')
  const [address, setAddress] = useSearchParams()
  const page = readPage(address.get('page'))
  const found = usePlacedOrders(page)
  const { data, error } = found

  const showPage = (next: number) => {
    setAddress(next > 0 ? { page: String(next + 1) } : {})
    window.scrollTo({ top: 0 })
  }

  if (error && (!data || isNoAccess(error))) {
    return <PlacedOrdersError onRetry={() => void found.refetch()} />
  }
  if (!data) return <p role="status">{t('list.loading')}</p>

  const { items = [], totalItems = 0, totalPages = 0 } = data
  if (items.length === 0) {
    return (
      <>
        <OldDataNotice queries={[found]} />
        {totalItems === 0 ? (
          <EmptyState title={t('list.emptyTitle')} text={t('list.emptyText')} />
        ) : (
          <EmptyState
            title={t('list.noPageTitle')}
            action={
              <Button variant="secondary" onClick={() => showPage(0)}>
                {t('list.firstPage')}
              </Button>
            }
          />
        )}
      </>
    )
  }
  return (
    <div className={styles.products} aria-busy={found.isPlaceholderData}>
      <OldDataNotice queries={[found]} />
      <ul className={styles.list} aria-label={t('list.title')}>
        {items.map((placed) => (
          <li key={placed.order?.id}>
            <PlacedOrderCard placed={placed} />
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
    </div>
  )
}

function PlacedOrderCard({ placed: { order = {}, dealer } }: Readonly<{ placed: PlacedOrder }>) {
  const { t } = useTranslation('supplyOrders')
  const title = t(`order.title.${order.kind ?? 'ORDER'}`, { id: order.id })
  return (
    <Card
      title={title}
      className={styles.card}
      action={<ReceivedOrderBadge status={order.status} mine />}
    >
      {dealer?.businessName && (
        <p className={styles.text}>{t('order.to', { name: dealer.businessName })}</p>
      )}
      <ReceivedOrderFacts order={order} mine />
      <Link
        to={`/supplies/orders/${String(order.id)}`}
        className={styles.shopLink}
        aria-label={t('order.openFor', { title })}
      >
        {t('order.open')}
      </Link>
    </Card>
  )
}
