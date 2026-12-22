import { useTranslation } from 'react-i18next'
import { Badge, Card } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import type { ForecastDay } from '../api/queries'
import styles from './ForecastDayCard.module.css'

const oneDecimal = new Intl.NumberFormat('en-LK', { maximumFractionDigits: 1 })

/**
 * The forecast for one day: every value with its unit. A value the weather service did not
 * give says "Not available", never 0 (ATC-032).
 */
export function ForecastDayCard({ day }: Readonly<{ day: ForecastDay }>) {
  const { t } = useTranslation('weather')

  const values = [
    { name: 'tempMax', value: day.tempMaxC, unit: '°C' },
    { name: 'tempMin', value: day.tempMinC, unit: '°C' },
    { name: 'rain', value: day.rainMm, unit: 'mm' },
    { name: 'rainChance', value: day.rainProbabilityPct, unit: '%' },
    { name: 'wind', value: day.windKmh, unit: 'km/h' },
    { name: 'humidity', value: day.humidityPct, unit: '%' },
  ] as const

  return (
    <Card
      title={day.date && formatReportDate(day.date)}
      action={day.date === todayInSriLanka() && <Badge>{t('day.today')}</Badge>}
    >
      <dl className={styles.values}>
        {values.map(({ name, value, unit }) => {
          // The server sends null for a value the source does not give
          const missing = value === null || value === undefined
          return (
            <div key={name} className={styles.value}>
              <dt>{t(`day.${name}`)}</dt>
              <dd className={missing ? styles.missing : undefined}>
                {missing ? t('day.notAvailable') : `${oneDecimal.format(value)} ${unit}`}
              </dd>
            </div>
          )
        })}
      </dl>
    </Card>
  )
}
