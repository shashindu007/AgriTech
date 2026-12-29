import { useTranslation } from 'react-i18next'
import { Badge, Card } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import type { ForecastDay } from '../api/queries'
import { ForecastValues } from './ForecastValues'

const ALL_VALUES = ['tempMax', 'tempMin', 'rain', 'rainChance', 'wind', 'humidity'] as const

/** The forecast for one day: every value with its unit (ATC-032). */
export function ForecastDayCard({ day }: Readonly<{ day: ForecastDay }>) {
  const { t } = useTranslation('weather')
  return (
    <Card
      headingLevel={3}
      title={day.date && formatReportDate(day.date)}
      action={day.date === todayInSriLanka() && <Badge>{t('day.today')}</Badge>}
    >
      <ForecastValues day={day} names={ALL_VALUES} />
    </Card>
  )
}
