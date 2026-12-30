import { useTranslation } from 'react-i18next'
import { Badge } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { InputOrderStatus, ReceivedOrder } from '../api/receivedOrders'
import styles from './Products.module.css'

const TONES = {
  NEW: 'alert',
  CONFIRMED: 'neutral',
  READY: 'ready',
  COMPLETED: 'green',
  CANCELLED: 'error',
} as const satisfies Record<InputOrderStatus, string>

/** Whether the farmer who sent it looks at it, and not the dealer (ATC-082) */
type Mine = { mine?: boolean }

export function ReceivedOrderBadge({
  status = 'NEW',
  mine = false,
}: Readonly<Pick<ReceivedOrder, 'status'> & Mine>) {
  const { t } = useTranslation('dealerOrders')
  return (
    <Badge tone={TONES[status]}>
      {t(mine && status === 'NEW' ? 'status.SENT' : `status.${status}`)}
    </Badge>
  )
}

/** What the farmer ordered or asked, with the prices of that day. */
export function ReceivedOrderFacts({
  order,
  mine = false,
}: Readonly<{ order: ReceivedOrder } & Mine>) {
  const { t, i18n } = useTranslation('dealerOrders')
  const { items = [], totalLkr, collection, message, createdAt } = order
  return (
    <>
      {createdAt && (
        <p className={styles.text}>{t('order.sentOn', { time: formatUpdatedAt(createdAt) })}</p>
      )}
      {items.length > 0 && (
        <ul className={styles.lines} aria-label={t('order.products')}>
          {items.map((item) => (
            <li key={item.productId}>
              <strong>{item.name}</strong>
              <span>
                {/* An enquiry is about a product, not about a number of packages */}
                {t(order.kind === 'ENQUIRY' ? 'order.asked' : 'order.line', {
                  amount: item.quantity,
                  size: formatQuantity(item.packageSize ?? 0),
                  unit: nameIn(item.packageUnit, i18n.language),
                  price: formatRupees(item.unitPriceLkr ?? 0),
                })}
              </span>
            </li>
          ))}
        </ul>
      )}
      {(message || collection || typeof totalLkr === 'number') && (
        <dl className={styles.facts}>
          {typeof totalLkr === 'number' && (
            <div>
              <dt>{t('order.total')}</dt>
              <dd>{formatRupees(totalLkr)}</dd>
            </div>
          )}
          {collection && (
            <div>
              <dt>{t('order.collection')}</dt>
              <dd>{t(`order.${collection}`)}</dd>
            </div>
          )}
          {message && (
            <div className={styles.wide}>
              <dt>{t(mine ? 'order.myMessage' : 'order.message')}</dt>
              <dd className={styles.description}>{message}</dd>
            </div>
          )}
        </dl>
      )}
    </>
  )
}
