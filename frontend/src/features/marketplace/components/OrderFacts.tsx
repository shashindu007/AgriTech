import { useTranslation } from 'react-i18next'
import { Badge, Tile } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { formatQuantity } from '../../../lib/quantity'
import type { Order, OrderStatus } from '../api/queries'
import { useDateIsOver } from '../hooks/useDateIsOver'
import styles from './ListingCard.module.css'
import offerStyles from './OfferForm.module.css'

const TONES = {
  OFFER_ACCEPTED: 'neutral',
  AWAITING_CONFIRMATION: 'alert',
  READY_FOR_COLLECTION: 'ready',
  COMPLETED: 'green',
  CANCELLED: 'error',
} as const satisfies Record<OrderStatus, string>

export function OrderStatusBadge({ status }: Readonly<{ status: OrderStatus }>) {
  const { t } = useTranslation('marketplace')
  return <Badge tone={TONES[status]}>{t(`orders.status.${status}`)}</Badge>
}

type OrderFactsProps = {
  order: Order
  /** The notes from the offer can be long, so the list leaves them to the page of the order */
  withTerms?: boolean
}

/** What was agreed in an order, and what comes next for the person who looks at it (ATC-070). */
export function OrderFacts({ order, withTerms = false }: Readonly<OrderFactsProps>) {
  const { t, i18n } = useTranslation('marketplace')
  const language = i18n.language
  // Without a side nothing is said about it: a guess could tell a buyer that they sell
  const { side, status = 'OFFER_ACCEPTED', collectionDate } = order
  const unit = nameIn(order.unit, language)
  const place = [nameIn(order.variety, language), nameIn(order.district, language)].filter(Boolean)
  const dateIsOver = useDateIsOver(collectionDate) && status === 'AWAITING_CONFIRMATION'

  const facts = [
    { label: t('orders.price', { unit }), value: formatRupees(order.unitPrice ?? 0) },
    { label: t('mine.quantity'), value: `${formatQuantity(order.quantity ?? 0)} ${unit}` },
    { label: t('offer.total'), value: formatRupees(order.totalAmount ?? 0) },
    {
      label: t(`orders.date.${dateKind(order)}`),
      value: collectionDate ? formatReportDate(collectionDate) : t('orders.date.notAgreed'),
    },
  ]

  return (
    <>
      <div className={styles.details}>
        {side && <Badge>{t(`orders.side.${side}`)}</Badge>}
        <span>{place.join(' · ')}</span>
      </div>
      <Tile>
        <dl className={styles.facts}>
          {facts.map((fact) => (
            <div key={fact.label}>
              <dt>{fact.label}</dt>
              <dd>{fact.value}</dd>
            </div>
          ))}
          {withTerms && order.collectionTerms && (
            <div className={offerStyles.notes}>
              <dt>{t('orders.terms')}</dt>
              <dd>{order.collectionTerms}</dd>
            </div>
          )}
        </dl>
      </Tile>
      {side && (
        <p className={styles.details}>
          {dateIsOver ? t(`orders.over.${side}`) : t(`orders.next.${side}.${status}`)}
        </p>
      )}
    </>
  )
}

/** A date that is only suggested must never look like the agreed one */
function dateKind({ collectionDate, status }: Order) {
  if (!collectionDate || status === 'CANCELLED') return 'plain'
  return status === 'AWAITING_CONFIRMATION' ? 'suggested' : 'agreed'
}
