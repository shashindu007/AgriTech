import { useTranslation } from 'react-i18next'
import { Badge, Card } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import type { TradeHistory } from '../api/tradeQueries'
import styles from './Trade.module.css'

const OFFER_STATUSES = ['PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'WITHDRAWN'] as const
const ORDER_STATUSES = [
  'OFFER_ACCEPTED',
  'AWAITING_CONFIRMATION',
  'READY_FOR_COLLECTION',
  'COMPLETED',
  'CANCELLED',
] as const

/** What the offer is about, who takes part, and where the offer and the order stand now. */
export function TradeSummary({ trade }: Readonly<{ trade: TradeHistory }>) {
  const { t, i18n } = useTranslation(['admin', 'marketplace'])
  const offerStatus = OFFER_STATUSES.find((known) => known === trade.offerStatus)
  const orderStatus = ORDER_STATUSES.find((known) => known === trade.orderStatus)
  const person = (trader: TradeHistory['farmer']) =>
    t('trades.person', { name: trader?.name ?? t('auditLog.removedUser'), id: trader?.id })

  return (
    <Card title={nameIn(trade.crop, i18n.language)}>
      <dl className={styles.facts}>
        <div>
          <dt>{t('trades.offer', { id: trade.offerId })}</dt>
          <dd>
            {offerStatus && (
              <Badge>{t(`offers.status.${offerStatus}`, { ns: 'marketplace' })}</Badge>
            )}
          </dd>
        </div>
        <div>
          <dt>
            {trade.orderId ? t('trades.order', { id: trade.orderId }) : t('trades.orderNone')}
          </dt>
          <dd>
            {orderStatus ? (
              <Badge tone={orderStatus === 'COMPLETED' ? 'green' : 'neutral'}>
                {t(`orders.status.${orderStatus}`, { ns: 'marketplace' })}
              </Badge>
            ) : (
              t('trades.notAccepted')
            )}
          </dd>
        </div>
        <div>
          <dt>{t('trades.role.farmer')}</dt>
          <dd>{person(trade.farmer)}</dd>
        </div>
        <div>
          <dt>{t('trades.role.buyer')}</dt>
          <dd>{person(trade.buyer)}</dd>
        </div>
      </dl>
    </Card>
  )
}
