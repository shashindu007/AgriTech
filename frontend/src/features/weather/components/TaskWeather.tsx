import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { ApiError } from '../../../api/client'
import { useActiveDistricts } from '../../../components/form/masterDataQueries'
import { Badge } from '../../../components/ui'
import { formatReportDate, formatUpdatedAt } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import { useForecast } from '../api/queries'
import { ForecastValues } from './ForecastValues'
import { taskDay } from './taskDay'
import styles from './TaskWeather.module.css'

/** What matters most for work in the field */
const TASK_VALUES = ['rainChance', 'rain', 'tempMax', 'wind'] as const

type TaskWeatherProps = {
  /** The plot of the task */
  plotId: number
  /** When the work is planned, as the server sends it */
  dueAt: string
}

/**
 * The forecast beside a planned task (ATC-037). It gives numbers and says how sure they are, never
 * that a day is safe or good: the farmer decides. A problem here never stops the task itself.
 */
export function TaskWeather({ plotId, dueAt }: Readonly<TaskWeatherProps>) {
  const { t, i18n } = useTranslation('weather')
  const { date, late, canChange } = taskDay(dueAt)
  // Tasks on the same plot share one request. A day too far ahead asks nothing.
  const { data: forecast, error } = useForecast(
    date === null ? undefined : { kind: 'plot', id: plotId },
  )
  const districts = useActiveDistricts()
  const town = nameIn(
    districts.data?.find((district) => district.id === forecast?.districtId),
    i18n.language,
  )

  // The plot itself, another plot on the farm, or the town when the farm has no place (ATC-031)
  const place = forecast?.place
  const placePlot = place?.locationPlotName ?? place?.plotName
  const placeText =
    place?.kind === 'PLOT' || place?.kind === 'FARM_PLOT'
      ? t('task.plotPlace', { plot: placePlot })
      : town && t('task.place', { district: town })

  if (error instanceof ApiError && (error.status === 401 || error.status === 403)) return null
  if (date === null) return <Note>{t('task.tooFar')}</Note>

  const weekLink = (
    <Link to={`/weather?plotId=${String(plotId)}`} className={styles.link}>
      {t('task.week')}
    </Link>
  )
  if (!forecast) {
    return error ? (
      <Note>
        {t('task.failed')} {weekLink}
      </Note>
    ) : (
      <Note>{t('task.loading')}</Note>
    )
  }
  const day = forecast.days?.find((item) => item.date === date)
  if (!day) {
    return (
      <Note>
        {t('task.noDay')} {weekLink}
      </Note>
    )
  }

  return (
    <div className={styles.weather}>
      <p className={styles.title}>
        {t('task.title', { date: formatReportDate(date) })}
        {forecast.stale && <Badge tone="alert">{t('task.old')}</Badge>}
      </p>
      {late && <p>{t('task.late')}</p>}
      <ForecastValues day={day} names={TASK_VALUES} />
      <p className={styles.about}>
        {placeText && <>{placeText} </>}
        {t('task.estimate')}
        {canChange && <> {t('task.canChange')}</>}
        {forecast.stale && <> {t('task.oldText')}</>}
      </p>
      <p className={styles.about}>
        {/* The licence of the data asks for this credit next to it (docs/weather.md) */}
        <a href="https://open-meteo.com/" target="_blank" rel="noreferrer" className={styles.link}>
          {t('result.credit')}
        </a>
        {forecast.fetchedAt && (
          <span>
            {t('result.updated')}{' '}
            <time dateTime={forecast.fetchedAt}>{formatUpdatedAt(forecast.fetchedAt)}</time>
          </span>
        )}
        {weekLink}
      </p>
    </div>
  )
}

/** One quiet line when there are no values to show */
function Note({ children }: Readonly<{ children: ReactNode }>) {
  return <p className={styles.about}>{children}</p>
}
