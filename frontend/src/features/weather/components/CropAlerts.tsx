import { useRef } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { useActiveDistricts } from '../../../components/form/masterDataQueries'
import { Alert, Button } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { useWeatherAlerts } from '../api/alertQueries'
import { CropAlertCard } from './CropAlertCard'
import styles from './CropAlerts.module.css'

/**
 * Possible weather risks for the farmer's own crops (ATC-034). Says clearly when they could not
 * be loaded, and never says that the weather is safe.
 */
export function CropAlerts() {
  const { t, i18n } = useTranslation('weatherAlerts')
  const alerts = useWeatherAlerts()
  const districts = useActiveDistricts()
  const heading = useRef<HTMLHeadingElement>(null)

  // Only farmers have alerts. The page itself tells everybody else to sign in.
  const { error } = alerts
  if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
    return null
  }

  return (
    <section className={styles.alerts} aria-labelledby="crop-alerts">
      <h2 id="crop-alerts" ref={heading} tabIndex={-1}>
        {t('title')}
      </h2>
      {error && (
        <Alert tone="error" title={t('state.errorTitle')}>
          <p>{t(alerts.data ? 'state.errorOldText' : 'state.errorText')}</p>
          <Button variant="secondary" onClick={() => void alerts.refetch()}>
            {t('state.retry')}
          </Button>
        </Alert>
      )}
      {alerts.isPending && (
        <p role="status" className={styles.muted}>
          {t('state.loading')}
        </p>
      )}
      {alerts.data?.length === 0 && !error && <p className={styles.muted}>{t('state.empty')}</p>}
      {alerts.data && alerts.data.length > 0 && (
        <ul className={styles.list}>
          {alerts.data.map((alert) => (
            <li key={alert.alertIds?.join()}>
              <CropAlertCard
                alert={alert}
                districtName={nameIn(
                  districts.data?.find((district) => district.id === alert.districtId),
                  i18n.language,
                )}
                // The button that had the focus is gone, so a keyboard user goes on from here
                onDismissed={() => heading.current?.focus()}
              />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
