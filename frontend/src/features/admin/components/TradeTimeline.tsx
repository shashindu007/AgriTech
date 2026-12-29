import { useTranslation } from 'react-i18next'
import { Card, EmptyState } from '../../../components/ui'
import { formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { AuditLogEntry } from '../api/auditQueries'
import type { TradeHistory } from '../api/tradeQueries'
import { useActionLabels } from '../hooks/useActionLabels'
import styles from './Trade.module.css'
import { tradeValues } from './tradeValues'

/** Why the system closed an open offer */
const REASONS = ['LISTING_REMOVED', 'FARMER_SUSPENDED', 'BUYER_SUSPENDED'] as const

/** Steps that ended the offer or the order without a sale: the dot has no fill */
const ENDED = [
  'OFFER_WITHDRAWN',
  'OFFER_REJECTED',
  'OFFER_EXPIRED',
  'OFFER_ENDED',
  'ORDER_CANCELLED',
]

/** Every recorded step of an offer and its order, the oldest first (ATC-075). */
export function TradeTimeline({ trade }: Readonly<{ trade: TradeHistory }>) {
  const { t } = useTranslation('admin')
  const changes = trade.changes ?? []

  return (
    <Card title={t('trades.steps')}>
      {changes.length === 0 ? (
        <EmptyState title={t('trades.emptyTitle')} text={t('trades.notRecorded')} />
      ) : (
        <>
          <ol className={styles.steps} aria-label={t('trades.steps')}>
            {changes.map((change) => (
              <li key={change.id} data-ended={ENDED.includes(change.action ?? '')}>
                <Step change={change} trade={trade} />
              </li>
            ))}
          </ol>
          <p className={styles.quiet}>{t('trades.notRecorded')}</p>
        </>
      )}
      <p className={styles.quiet}>{t('trades.private')}</p>
    </Card>
  )
}

function Step({ change, trade }: Readonly<{ change: AuditLogEntry; trade: TradeHistory }>) {
  const { t, i18n } = useTranslation('admin')
  const actionLabels = useActionLabels()
  const who = useWho(change, trade)
  const values = tradeValues(change, t, nameIn(trade.unit, i18n.language))
  const because = REASONS.find((reason) => reason === change.after?.because)

  return (
    <>
      <p className={styles.action}>{actionLabels(change.action ?? '')}</p>
      <p className={styles.quiet}>
        {who} · {formatUpdatedAt(change.createdAt ?? '')}
      </p>
      {because && <p>{t(`trades.because.${because}`)}</p>}
      {values.length > 0 && (
        <dl className={styles.values}>
          {values.map(({ field, now, was }) => (
            <div key={field}>
              <dt>{t(`trades.field.${field}`)}</dt>
              <dd>
                {now}
                {was && <span className={styles.was}>{t('trades.was', { value: was })}</span>}
              </dd>
            </div>
          ))}
        </dl>
      )}
    </>
  )
}

/** The side that took this step, with the name */
function useWho({ actorId, actorName }: AuditLogEntry, trade: TradeHistory): string {
  const { t } = useTranslation('admin')
  if (!actorId) return t('auditLog.bySystem')
  const name = actorName ?? t('auditLog.removedUser')
  if (actorId === trade.farmer?.id) return t('trades.by.farmer', { name })
  if (actorId === trade.buyer?.id) return t('trades.by.buyer', { name })
  return t('auditLog.by', { name, id: actorId })
}
