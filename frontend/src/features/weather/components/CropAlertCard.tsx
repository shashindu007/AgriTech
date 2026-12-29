import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert, Button } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { useDismissAlert, type WeatherAlert } from '../api/alertQueries'
import styles from './CropAlerts.module.css'

type CropAlertCardProps = {
  alert: WeatherAlert
  /** In the screen's language; empty while the districts are loading */
  districtName: string
  onDismissed: () => void
}

/** One risk on one day, with the crops it may affect, and where the number comes from. */
export function CropAlertCard({ alert, districtName, onDismissed }: Readonly<CropAlertCardProps>) {
  const { t, i18n } = useTranslation('weatherAlerts')
  const dismiss = useDismissAlert()

  const risk = nameIn(
    { nameEn: alert.messageEn, nameSi: alert.messageSi, nameTa: alert.messageTa },
    i18n.language,
  )
  const date = formatReportDate(alert.forecastDate ?? '')
  const day = alert.forecastDate === todayInSriLanka() ? t('card.today', { date }) : date
  // The plot, or the town when the farm has no place on the map (ATC-031)
  const place =
    alert.place?.kind === 'DISTRICT_TOWN'
      ? districtName && t('card.place', { district: districtName })
      : t('card.plotPlace', { plot: alert.place?.locationPlotName ?? alert.place?.plotName })
  const title = `${risk}: ${day}`

  return (
    <Alert tone="warning" title={title}>
      <div className={styles.card}>
        {alert.condition && (
          <p>{t(`card.value.${alert.condition}`, { value: alert.forecastValue })}</p>
        )}
        <div>
          <p>{t('card.crops')}</p>
          <ul className={styles.crops}>
            {alert.crops?.map((item) => (
              <li key={item.cropCycleId}>
                {nameIn(item.crop, i18n.language)} ({item.plotName})
              </li>
            ))}
          </ul>
        </div>
        <p>
          {place && <>{place} </>}
          {t('card.notCertain')}
        </p>
        <p className={styles.source}>
          <a href="https://open-meteo.com/" target="_blank" rel="noreferrer">
            {t('card.credit')}
          </a>
          {alert.fetchedAt && (
            <span>
              {t('card.updated')}{' '}
              <time dateTime={alert.fetchedAt}>{formatUpdatedAt(alert.fetchedAt)}</time>
            </span>
          )}
        </p>
        {dismiss.isError && <p role="alert">{t('card.dismissError')}</p>}
        <div className={styles.actions}>
          <Link to={`/weather?plotId=${String(alert.place?.plotId)}`}>{t('card.forecast')}</Link>
          <Link to="/guidance">{t('card.guidance')}</Link>
          <Button
            variant="secondary"
            disabled={dismiss.isPending}
            aria-label={`${t('card.dismiss')}: ${title}`}
            onClick={() => dismiss.mutate(alert.alertIds ?? [], { onSuccess: onDismissed })}
          >
            {t('card.dismiss')}
          </Button>
        </div>
      </div>
    </Alert>
  )
}
