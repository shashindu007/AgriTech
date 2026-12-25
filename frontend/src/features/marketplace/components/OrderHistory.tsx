import { useTranslation } from 'react-i18next'
import { Card, Tile } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import type { Order, OrderDetails } from '../api/queries'
import styles from './OrderHistory.module.css'

type OrderHistoryProps = {
  history: NonNullable<OrderDetails['history']>
  /** Whether I sell or buy: my own steps are shown as "You" */
  side: Order['side']
}

/** Every step of an order, the oldest first, with who took it and when (ATC-070). */
export function OrderHistory({ history, side }: Readonly<OrderHistoryProps>) {
  const { t } = useTranslation('marketplace')

  const who = (changedBy: (typeof history)[number]['changedBy']) => {
    if (!changedBy) return undefined
    return changedBy === side ? t('orders.who.me') : t(`orders.who.${changedBy}`)
  }

  return (
    <Card title={t('orders.history')}>
      <ol className={styles.steps} aria-label={t('orders.history')}>
        {history.map((step) => (
          <li key={`${String(step.changedAt)} ${String(step.status)}`}>
            <Tile className={styles.step}>
              <p className={styles.status}>
                {t(`orders.status.${step.status ?? 'OFFER_ACCEPTED'}`)}
              </p>
              <p className={styles.details}>
                {[who(step.changedBy), formatUpdatedAt(step.changedAt ?? '')]
                  .filter(Boolean)
                  .join(' · ')}
              </p>
              {step.note && <p className={styles.note}>{step.note}</p>}
            </Tile>
          </li>
        ))}
      </ol>
    </Card>
  )
}
