import { useTranslation } from 'react-i18next'
import { Badge, Tile } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import type { MarketPrice, useReferencePrices } from '../api/queries'
import { isOldReport } from './isOldReport'
import type { ComparedPrice } from './comparePrices'
import styles from './PriceAlertForm.module.css'
import { sourceLabel } from './sourceLabel'
import { unitLabel } from './unitLabel'

type LatestPriceProps = {
  /** The prices for the crop, market and price type in the form */
  prices: ReturnType<typeof useReferencePrices>
  /** The newest one that can be compared with the target */
  latest?: ComparedPrice
  /** The unit in the form */
  unitCode?: string
}

/**
 * The newest reference price for what the farmer chose, with its source and report date, so the
 * target is not a guess (ATC-052).
 */
export function LatestPrice({ prices, latest, unitCode }: Readonly<LatestPriceProps>) {
  const { t, i18n } = useTranslation('priceAlerts')
  const { t: pricesT } = useTranslation('prices')
  const labelOf = (unit: MarketPrice['unit']) => unitLabel(unit, pricesT, i18n.language)

  const content = () => {
    if (latest) {
      const { price, amount } = latest
      const { reportDate = '', source, unit } = price
      const details = [
        price.varietyName,
        price.market?.name,
        reportDate && formatReportDate(reportDate),
        source && sourceLabel(source, pricesT),
      ]
      return (
        <>
          <p className={styles.amount}>
            {t('latest.price', {
              price: pricesT('row.perUnit', { price: formatRupees(amount), unit: labelOf(unit) }),
            })}
            {isOldReport(reportDate, [price]) && <Badge tone="alert">{pricesT('group.old')}</Badge>}
          </p>
          <p>{details.filter(Boolean).join(' · ')}</p>
        </>
      )
    }
    // While other choices load, the query still has the prices of the last ones
    if (prices.data && !prices.isPlaceholderData) {
      const otherUnits = (prices.data.items ?? [])
        .filter(({ unit }) => unit?.code !== unitCode)
        .map(({ unit }) => labelOf(unit))
      return (
        <p>
          {otherUnits.length > 0
            ? t('latest.otherUnit', { units: [...new Set(otherUnits)].join(', ') })
            : t('latest.none')}
        </p>
      )
    }
    return <p>{prices.isError || prices.isPaused ? t('latest.loadError') : t('latest.loading')}</p>
  }

  return (
    <Tile role="status" className={styles.latest}>
      {content()}
    </Tile>
  )
}
