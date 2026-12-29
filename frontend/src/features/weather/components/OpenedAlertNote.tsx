import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import { useWeatherAlerts } from '../api/alertQueries'

type OpenedAlertNoteProps = {
  /** From the link of the notification: HEAVY_RAIN:2027-01-01 */
  alert: string
}

/**
 * A notification stays in the list when its alert is gone. Then this says why the farmer does not
 * find it below (ATC-038). We do not know the reason, so it never says that the risk is over.
 */
export function OpenedAlertNote({ alert }: Readonly<OpenedAlertNoteProps>) {
  const { t } = useTranslation('weatherAlerts')
  const alerts = useWeatherAlerts()
  const [seen, setSeen] = useState(false)

  const [, condition, date] = /^([A-Z_]+):(\d{4}-\d{2}-\d{2})$/.exec(alert) ?? []
  if (!condition || !date) return null

  if (date < todayInSriLanka()) {
    return <Alert tone="warning">{t('opened.past', { date: formatReportDate(date) })}</Alert>
  }

  const listed = alerts.data?.some(
    (item) => item.condition === condition && item.forecastDate === date,
  )
  // Seen once is enough: a farmer who hides it now needs no explanation
  if (listed && !seen) setSeen(true)
  // Only a new list that really loaded can say that the alert is gone
  if (listed || seen || !alerts.isSuccess || !alerts.isFetchedAfterMount) return null

  return (
    <Alert tone="warning" title={t('opened.goneTitle')}>
      {t('opened.goneText')}
    </Alert>
  )
}
