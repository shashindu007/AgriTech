import { useTranslation } from 'react-i18next'
import { once } from '../../../lib/once'
import type { ForecastDay } from '../api/queries'
import styles from './ForecastValues.module.css'

const oneDecimal = once(() => new Intl.NumberFormat('en-LK', { maximumFractionDigits: 1 }))

const VALUES = {
  tempMax: { field: 'tempMaxC', unit: '°C' },
  tempMin: { field: 'tempMinC', unit: '°C' },
  rain: { field: 'rainMm', unit: 'mm' },
  rainChance: { field: 'rainProbabilityPct', unit: '%' },
  wind: { field: 'windKmh', unit: 'km/h' },
  humidity: { field: 'humidityPct', unit: '%' },
} as const

export type ForecastValueName = keyof typeof VALUES

type ForecastValuesProps = {
  day: ForecastDay
  /** Which values to show, in this order */
  names: readonly ForecastValueName[]
}

/**
 * Values of one forecast day with their units. A value the weather service did not give says
 * "Not available", never 0 (ATC-032).
 */
export function ForecastValues({ day, names }: Readonly<ForecastValuesProps>) {
  const { t } = useTranslation('weather')
  return (
    <dl className={styles.values}>
      {names.map((name) => {
        const { field, unit } = VALUES[name]
        // The server sends null for a value the source does not give
        const value: number | null | undefined = day[field]
        const missing = value === null || value === undefined
        return (
          <div key={name} className={styles.value}>
            <dt>{t(`day.${name}`)}</dt>
            <dd className={missing ? styles.missing : undefined}>
              {missing ? t('day.notAvailable') : `${oneDecimal().format(value)} ${unit}`}
            </dd>
          </div>
        )
      })}
    </dl>
  )
}
