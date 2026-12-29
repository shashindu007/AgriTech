import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Card, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { nameIn } from '../../../lib/names'
import { useOrder } from '../api/queries'
import { CancelOrder } from '../components/CancelOrder'
import { FinalQuantity } from '../components/FinalQuantity'
import cardStyles from '../components/ListingCard.module.css'
import { isNoAccess } from '../../../lib/queryProblems'
import { OrderActions } from '../components/OrderActions'
import { OrderFacts, OrderStatusBadge } from '../components/OrderFacts'
import { OrderHistory } from '../components/OrderHistory'
import { OrdersError } from '../components/OrdersError'
import styles from './MyOrdersPage.module.css'

/**
 * One order (ATC-070, ATC-071, ATC-074): the terms, what happened, and the next step. The server shows it only to its
 * farmer and its buyer, and never says who the other one is.
 */
export function OrderPage() {
  const { t } = useTranslation('marketplace')
  // The browser keeps the place in the long list of orders, so start at the top
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [])

  return (
    <div className={styles.page}>
      <Link to="/market/orders" className={styles.back}>
        {t('orders.back')}
      </Link>
      <Details id={readId(useParams().id ?? null)} />
    </div>
  )
}

function Details({ id }: Readonly<{ id: number | undefined }>) {
  const { t, i18n } = useTranslation('marketplace')
  const { data, error, refetch } = useOrder(id)

  if (id === undefined || (error instanceof ApiError && error.status === 404)) {
    return (
      <Alert tone="warning" title={t('orders.notFoundTitle')}>
        {t('orders.notFoundText')}
      </Alert>
    )
  }
  if (error && (!data || isNoAccess(error))) {
    return <OrdersError error={error} onRetry={() => void refetch()} />
  }
  if (!data) return <p role="status">{t('page.loading')}</p>

  const { order = {}, history = [] } = data
  return (
    <>
      <PageHeader title={nameIn(order.crop, i18n.language)} />
      {/* When only a reload fails, the order stays, but the user knows it may be old */}
      {error && (
        <OrdersError
          error={error}
          oldDataText={t('orders.reloadOneError')}
          onRetry={() => void refetch()}
        />
      )}
      <Card
        title={t('orders.about')}
        className={cardStyles.card}
        action={<OrderStatusBadge status={order.status ?? 'OFFER_ACCEPTED'} />}
      >
        <OrderFacts order={order} withTerms />
      </Card>
      <OrderActions key={`date ${String(order.id)}`} order={order} />
      <FinalQuantity key={`quantity ${String(order.id)}`} order={order} />
      <CancelOrder key={`cancel ${String(order.id)}`} order={order} />
      <OrderHistory history={history} side={order.side} />
    </>
  )
}
