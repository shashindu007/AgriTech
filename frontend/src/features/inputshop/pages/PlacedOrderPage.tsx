import { useEffect } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Card, PageHeader } from '../../../components/ui'
import { readId } from '../../../lib/addressValues'
import { isNoAccess } from '../../../lib/queryProblems'
import { usePlacedOrder, type PlacedOrder } from '../api/placedOrders'
import { PlacedOrdersError } from '../components/PlacedOrdersError'
import styles from '../components/Products.module.css'
import { ReceivedOrderBadge, ReceivedOrderFacts } from '../components/ReceivedOrderFacts'

/** One order or enquiry the farmer sent, with its status and the dealer (ATC-082). */
export function PlacedOrderPage() {
  const { t } = useTranslation('supplyOrders')
  useEffect(() => {
    window.scrollTo({ top: 0 })
  }, [])

  return (
    <div className={styles.page}>
      <Link to="/supplies/orders" className={styles.shopLink}>
        {t('order.back')}
      </Link>
      <Details id={readId(useParams().id ?? null)} />
    </div>
  )
}

function Details({ id }: Readonly<{ id: number | undefined }>) {
  const { t } = useTranslation('supplyOrders')
  // Set after sending it (OrderSupply)
  const state = useLocation().state as { sent?: boolean } | null
  const found = usePlacedOrder(id)
  const { data, error } = found

  if (id === undefined || (error instanceof ApiError && error.status === 404)) {
    return (
      <Alert title={t('error.notFoundTitle')}>
        <p>{t('error.notFoundText')}</p>
      </Alert>
    )
  }
  if (error && (!data || isNoAccess(error))) {
    return <PlacedOrdersError onRetry={() => void found.refetch()} />
  }
  if (!data) return <p role="status">{t('order.loading')}</p>

  const { order = {}, dealer } = data
  const kind = order.kind ?? 'ORDER'
  return (
    <>
      <PageHeader title={t(`order.title.${kind}`, { id: order.id })} />
      {state?.sent && order.status === 'NEW' && (
        <Alert tone="success">{t(`order.sent.${kind}`)}</Alert>
      )}
      <OldDataNotice queries={[found]} />
      <Card
        title={t(`order.about.${kind}`)}
        className={styles.card}
        action={<ReceivedOrderBadge status={order.status} mine />}
      >
        <ReceivedOrderFacts order={order} mine />
      </Card>
      <Dealer dealer={dealer} />
    </>
  )
}

function Dealer({ dealer = {} }: Readonly<Pick<PlacedOrder, 'dealer'>>) {
  const { t } = useTranslation('supplyOrders')
  return (
    <Card title={dealer.businessName ?? t('dealer.title')} className={styles.card}>
      <p className={styles.text}>{t(textOf(dealer))}</p>
      {dealer.hasShop && (
        <Link to={`/shops/${String(dealer.id)}`} className={styles.shopLink}>
          {t('dealer.openShop')}
        </Link>
      )}
    </Card>
  )
}

function textOf(dealer: NonNullable<PlacedOrder['dealer']>) {
  if (!dealer.businessName) return 'dealer.gone'
  return dealer.hasShop ? 'dealer.call' : 'dealer.noShop'
}
