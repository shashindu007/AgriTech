import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import type { Order } from '../api/queries'
import styles from './ListingCard.module.css'
import { OrderFacts, OrderStatusBadge } from './OrderFacts'

/** One order in the list of the farmer or the buyer (ATC-070). */
export function OrderCard({ order }: Readonly<{ order: Order }>) {
  const { t, i18n } = useTranslation('marketplace')
  const crop = nameIn(order.crop, i18n.language)
  return (
    <Card
      title={crop}
      className={styles.card}
      action={<OrderStatusBadge status={order.status ?? 'OFFER_ACCEPTED'} />}
    >
      <OrderFacts order={order} />
      <Link
        to={`/market/orders/${String(order.id)}`}
        className={styles.open}
        aria-label={t('orders.openFor', { crop })}
      >
        {t('orders.open')}
      </Link>
    </Card>
  )
}
