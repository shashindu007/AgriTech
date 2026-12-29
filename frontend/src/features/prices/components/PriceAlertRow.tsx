import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Button, Tile } from '../../../components/ui'
import { formatRupees, formatUpdatedAt } from '../../../lib/format'
import type { PriceAlertAction } from '../api/alertMutations'
import type { PriceAlert } from '../api/alertQueries'
import { AlertAbout } from './AlertAbout'
import styles from './PriceAlertRow.module.css'
import { unitLabel } from './unitLabel'

type PriceAlertRowProps = {
  alert: PriceAlert
  /** The user came here for this one, from a notification */
  pointedAt: boolean
  /** Its form was just closed, so a keyboard user goes on from the button that opened it */
  formClosed: boolean
  /** A change is being saved, so no button works */
  pending: boolean
  onAction: (action: PriceAlertAction['action']) => void
  onChange: () => void
}

/** Runs once, when the row appears */
const bringIntoView = (row: HTMLLIElement | null) => row?.scrollIntoView?.({ block: 'center' })

/** The prices page with the prices this alert is about */
function pricesAddress({ crop, market, priceType }: PriceAlert) {
  const filters = new URLSearchParams({ cropId: String(crop?.id), priceType: String(priceType) })
  if (market) filters.set('marketId', String(market.id))
  return `/prices?${filters.toString()}`
}

/** One price alert (ATC-052): the crop, the target, and when a report reached it. */
export function PriceAlertRow({
  alert,
  pointedAt,
  formClosed,
  pending,
  onAction,
  onChange,
}: Readonly<PriceAlertRowProps>) {
  const { t, i18n } = useTranslation('priceAlerts')
  const { t: pricesT } = useTranslation('prices')
  const [removing, setRemoving] = useState(false)
  const target = pricesT('row.perUnit', {
    price: formatRupees(alert.targetPriceLkr ?? 0),
    unit: unitLabel(alert.unit, pricesT, i18n.language),
  })

  return (
    <li ref={pointedAt ? bringIntoView : undefined}>
      <Tile className={pointedAt ? `${styles.row} ${styles.pointedAt}` : styles.row}>
        <AlertAbout alert={alert} />
        <p className={styles.target}>
          {t(`row.${alert.direction ?? 'AT_OR_ABOVE'}`, { price: target })}
        </p>
        {!alert.active && alert.reachedAt && (
          <p className={styles.details}>
            {t('row.reachedAt', { time: formatUpdatedAt(alert.reachedAt) })}
          </p>
        )}
        <Link to={pricesAddress(alert)} className={styles.link}>
          {t('row.prices')}
        </Link>
        {removing ? (
          <div role="group" aria-label={t('row.remove')} className={styles.confirm}>
            <p>{t('row.confirm')}</p>
            <div className={styles.buttons}>
              <Button disabled={pending} onClick={() => onAction('remove')}>
                {t('row.confirmYes')}
              </Button>
              <Button variant="secondary" disabled={pending} onClick={() => setRemoving(false)}>
                {t('row.confirmNo')}
              </Button>
            </div>
          </div>
        ) : (
          <div className={styles.buttons}>
            {!alert.active && (
              <Button disabled={pending} onClick={() => onAction('reactivate')}>
                {t('row.reactivate')}
              </Button>
            )}
            <Button
              variant="secondary"
              autoFocus={formClosed}
              disabled={pending}
              onClick={onChange}
            >
              {t('row.change')}
            </Button>
            <Button variant="secondary" disabled={pending} onClick={() => setRemoving(true)}>
              {t('row.remove')}
            </Button>
          </div>
        )}
      </Tile>
    </li>
  )
}
