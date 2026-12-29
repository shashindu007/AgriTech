import { useTranslation } from 'react-i18next'
import { nameIn } from '../../../lib/names'
import type { PriceAlert } from '../api/alertQueries'
import styles from './PriceAlertRow.module.css'

/** Which prices an alert is about: the crop, the price type and the market. */
export function AlertAbout({ alert }: Readonly<{ alert: PriceAlert }>) {
  const { t, i18n } = useTranslation('priceAlerts')
  const { t: pricesT } = useTranslation('prices')
  const { crop, priceType, market } = alert

  return (
    <div>
      <p className={styles.crop}>{nameIn(crop, i18n.language)}</p>
      <p className={styles.details}>
        {[priceType && pricesT(`priceType.${priceType}`), market?.name ?? t('form.anyMarket')]
          .filter(Boolean)
          .join(' · ')}
      </p>
    </div>
  )
}
