import { useTranslation } from 'react-i18next'
import { Alert, EmptyState } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt } from '../../../lib/format'
import type { Forecast } from '../api/queries'
import { ForecastDayCard } from './ForecastDayCard'
import styles from './ForecastResult.module.css'

type ForecastResultProps = {
  forecast: Forecast
  /** The chosen district in the screen's language */
  districtName: string
}

/**
 * A forecast with its place, period, update time and source. An old forecast is clearly
 * marked, because the weather may have changed since.
 */
export function ForecastResult({ forecast, districtName }: Readonly<ForecastResultProps>) {
  const { t } = useTranslation('weather')
  const days = forecast.days ?? []
  const first = days[0]?.date
  const last = days.at(-1)?.date
  const updatedAt = forecast.fetchedAt

  if (!first || !last) {
    return <EmptyState title={t('state.emptyTitle')} text={t('state.emptyText')} />
  }

  return (
    <div className={styles.result}>
      {forecast.stale && (
        <Alert tone="warning" title={t('state.oldTitle')}>
          {t('state.oldText')}
        </Alert>
      )}
      <div className={styles.about}>
        <h2>{t('result.title', { district: districtName })}</h2>
        <p>
          {t('result.period', { from: formatReportDate(first), to: formatReportDate(last) })}{' '}
          {t('result.estimate')}
        </p>
        {updatedAt && (
          <p>
            {t('result.updated')} <time dateTime={updatedAt}>{formatUpdatedAt(updatedAt)}</time>
          </p>
        )}
      </div>
      <ul className={styles.days}>
        {days.map((day) => (
          <li key={day.date}>
            <ForecastDayCard day={day} />
          </li>
        ))}
      </ul>
      {/* The licence of the data asks for this credit next to it (docs/weather.md) */}
      <p className={styles.credit}>
        <a href="https://open-meteo.com/" target="_blank" rel="noreferrer">
          {t('result.credit')}
        </a>
        <a href="https://creativecommons.org/licenses/by/4.0/" target="_blank" rel="noreferrer">
          CC BY 4.0
        </a>
      </p>
    </div>
  )
}
