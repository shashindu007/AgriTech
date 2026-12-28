import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { DistrictSelect } from '../../../components/form'
import { useActiveDistricts } from '../../../components/form/masterDataQueries'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { isNoAccess } from '../../../lib/queryProblems'
import { useForecast } from '../api/queries'
import { CropAlerts } from '../components/CropAlerts'
import { ForecastResult } from '../components/ForecastResult'
import { WarningBanner } from '../components/WarningBanner'
import styles from './WeatherPage.module.css'

/**
 * Weather forecast (ATC-032) for the main town of a district. A saved plot or a point on the
 * map comes with ATC-031. The district is kept in the page address (/weather?districtId=4), so
 * a reload or a saved link shows the same place. Official warnings (ATC-035) load on their own, so
 * they still show when the forecast does not.
 */
export function WeatherPage() {
  const { t, i18n } = useTranslation('weather')
  const [searchParams, setSearchParams] = useSearchParams()
  const districts = useActiveDistricts()

  // A district that is not in the list (an old or edited link) counts as not chosen, so the
  // drop-down and the forecast always agree
  const wanted = searchParams.get('districtId')
  const district = districts.data?.find((item) => String(item.id) === wanted)
  const forecast = useForecast(district?.id)

  const chooseDistrict = (id: string) =>
    setSearchParams(id ? { districtId: id } : {}, { replace: true })

  return (
    <div className={styles.page}>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      <CropAlerts />
      <Card>
        <DistrictSelect
          label={t('page.district')}
          value={district ? String(district.id) : ''}
          onChange={(event) => chooseDistrict(event.target.value)}
        />
      </Card>
      {district?.id !== undefined && <WarningBanner key={district.id} districtId={district.id} />}
      <OldDataNotice queries={[forecast]} />
      {content()}
    </div>
  )

  function content() {
    const failed = [districts, forecast].find(
      (query) => query.isError && (!query.data || isNoAccess(query.error)),
    )
    if (failed) {
      return <LoadError error={failed.error} onRetry={() => void failed.refetch()} />
    }
    if (districts.isPending || forecast.isLoading) {
      return (
        <p role="status" className={styles.loading}>
          {t('state.loading')}
        </p>
      )
    }
    if (!district || !forecast.data) {
      return <EmptyState title={t('state.chooseTitle')} text={t('state.chooseText')} />
    }
    return (
      <ForecastResult forecast={forecast.data} districtName={nameIn(district, i18n.language)} />
    )
  }
}

function LoadError({ error, onRetry }: Readonly<{ error: unknown; onRetry: () => void }>) {
  const { t } = useTranslation('weather')
  const status = error instanceof ApiError ? error.status : undefined

  if (status === 401 || status === 403) {
    return (
      <Alert tone="error" title={t('state.noAccessTitle')}>
        {t('state.noAccessText')}
      </Alert>
    )
  }
  // 503: our server works, but the weather service does not, so "check your internet" is wrong
  const serviceDown = status === 503
  return (
    <div className={styles.error}>
      <Alert tone="error" title={t(serviceDown ? 'state.downTitle' : 'state.errorTitle')}>
        {t(serviceDown ? 'state.downText' : 'state.errorText')}
      </Alert>
      <Button variant="secondary" onClick={onRetry}>
        {t('state.retry')}
      </Button>
    </div>
  )
}
