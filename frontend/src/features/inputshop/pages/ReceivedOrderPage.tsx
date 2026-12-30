import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Card, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { isNoAccess } from '../../../lib/queryProblems'
import { useReceivedOrder } from '../api/receivedOrders'
import { FarmerContact } from '../components/FarmerContact'
import { OrderSteps } from '../components/OrderSteps'
import styles from '../components/Products.module.css'
import { ReceivedOrderBadge, ReceivedOrderFacts } from '../components/ReceivedOrderFacts'
import { ReceivedOrdersError } from '../components/ReceivedOrdersError'

/** One order or enquiry a dealer received: what the farmer wants, and the next step (ATC-083). */
export function ReceivedOrderPage() {
  const { t } = useTranslation('dealerOrders')
  // The browser keeps the place in the long list of orders, so start at the top
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [])

  return (
    <div className={styles.page}>
      <Link to="/shop/orders" className={styles.shopLink}>
        {t('order.back')}
      </Link>
      <Details id={readId(useParams().id ?? null)} />
    </div>
  )
}

function Details({ id }: Readonly<{ id: number | undefined }>) {
  const { t } = useTranslation('dealerOrders')
  const found = useReceivedOrder(id)
  const { data, error } = found

  if (id === undefined || (error instanceof ApiError && error.status === 404)) {
    return (
      <Alert title={t('error.notFoundTitle')}>
        <p>{t('error.notFoundText')}</p>
      </Alert>
    )
  }
  if (error && (!data || isNoAccess(error))) {
    return <ReceivedOrdersError error={error} onRetry={() => void found.refetch()} />
  }
  if (!data) return <p role="status">{t('order.loading')}</p>

  const { order = {}, farmer } = data
  return (
    <>
      <PageHeader title={t(`order.title.${order.kind ?? 'ORDER'}`, { id: order.id })} />
      <OldDataNotice queries={[found]} />
      <Card
        title={t(`order.about.${order.kind ?? 'ORDER'}`)}
        className={styles.card}
        action={<ReceivedOrderBadge status={order.status} />}
      >
        <ReceivedOrderFacts order={order} />
      </Card>
      <OrderSteps key={order.id} {...data} />
      <FarmerContact farmer={farmer} />
    </>
  )
}
