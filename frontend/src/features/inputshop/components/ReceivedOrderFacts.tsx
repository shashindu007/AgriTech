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

export function ReceivedOrderBadge({ status = 'NEW' }: Readonly<Pick<ReceivedOrder, 'status'>>) {
  const { t } = useTranslation('dealerOrders')
  return <Badge tone={TONES[status]}>{t(`status.${status}`)}</Badge>
}

/** What the farmer ordered or asked, with the prices of that day. */
export function ReceivedOrderFacts({ order }: Readonly<{ order: ReceivedOrder }>) {
  const { t, i18n } = useTranslation('dealerOrders')
  const { items = [], totalLkr, message, createdAt } = order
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
                {t('order.line', {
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
      {(message || typeof totalLkr === 'number') && (
        <dl className={styles.facts}>
          {typeof totalLkr === 'number' && (
            <div>
              <dt>{t('order.total')}</dt>
              <dd>{formatRupees(totalLkr)}</dd>
            </div>
          )}
          {message && (
            <div className={styles.wide}>
              <dt>{t('order.message')}</dt>
              <dd className={styles.description}>{message}</dd>
            </div>
          )}
        </dl>
      )}
    </>
  )
}
