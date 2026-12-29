import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { DistrictSelect } from '../../../components/form'
import { useActiveDistricts } from '../../../components/form/masterDataQueries'
import type { LatLng } from '../../../components/map/mapSettings'
import { OldDataNotice } from '../../../components/status/OldDataNotice'
import { Alert, Button, Card, EmptyState, PageHeader } from '../../../components/ui'
import { nameIn } from '../../../lib/names'
import { isNoAccess } from '../../../lib/queryProblems'
import { hasAnyRole, useSessionStore } from '../../../stores/session'
import { useForecast, useMyFarms, useMyPlots, type WeatherPlace } from '../api/queries'
import { CropAlerts } from '../components/CropAlerts'
import { ForecastResult } from '../components/ForecastResult'
import { MapPlaceForm } from '../components/MapPlaceForm'
import { OpenedAlertNote } from '../components/OpenedAlertNote'
import { PlaceChooser, type PlaceChoice } from '../components/PlaceChooser'
import { PlotPlaceNote } from '../components/PlotPlaceNote'
import { WarningBanner } from '../components/WarningBanner'
import styles from './WeatherPage.module.css'

/**
 * Weather forecast (ATC-032) for one of my plots, a place on the map (ATC-031) or the main town of a
 * district. A farmer sees the first plot at once. The plot or district is kept in the page address
 * (/weather?plotId=7), so a reload or a saved link shows the same place. A map place is not: it may
 * be somebody's field, and addresses are saved and shared. Official warnings (ATC-035) load on
 * their own, so they still show when the forecast does not.
 */
export function WeatherPage() {
  const { t, i18n } = useTranslation('weather')
  const [searchParams, setSearchParams] = useSearchParams()
  const [mapPoint, setMapPoint] = useState<LatLng>()
  const isFarmer = useSessionStore((state) => hasAnyRole(state.user, ['FARMER']))
  const districts = useActiveDistricts()
  const plots = useMyPlots(isFarmer)
  const farms = useMyFarms(isFarmer)

  // From a notification (ATC-038)
  const openedAlert = searchParams.get('alert')
  const wantsMap = searchParams.get('place') === 'map'
  const wantsDistrict = searchParams.get('place') === 'district' || searchParams.has('districtId')
  const wantsPlot = !wantsMap && !wantsDistrict
  // A plot that is not in the list (removed, or an old link) counts as not chosen
  const plot = wantsPlot
    ? (plots.data?.find((item) => String(item.id) === searchParams.get('plotId')) ??
      plots.data?.[0])
    : undefined

  // A district that is not in the list (an old or edited link) counts as not chosen, so the
  // drop-down and the forecast always agree
  const wanted = searchParams.get('districtId')
  const district =
    wantsMap || plot ? undefined : districts.data?.find((item) => String(item.id) === wanted)

  const place = chosenPlace()
  const forecast = useForecast(place)

  const warningsDistrict =
    district?.id ??
    (plot &&
      (farms.data?.find((farm) => farm.id === plot.farmId)?.districtId ??
        forecast.data?.districtId ??
        undefined))
  // Never guessed: a wrong district would hide a real warning
  const warningsNeedDistrict =
    wantsMap || (plot && farms.isError && !warningsDistrict && !forecast.isLoading)

  const choice: PlaceChoice = wantsMap ? 'map' : plot?.id ? `plot:${plot.id}` : 'district'
  const choose = (next: PlaceChoice) =>
    setSearchParams(
      next.startsWith('plot:') ? { plotId: next.slice('plot:'.length) } : { place: next },
      { replace: true },
    )
  const chooseDistrict = (id: string) =>
    setSearchParams(id ? { districtId: id } : { place: 'district' }, { replace: true })

  return (
    <div className={styles.page}>
      <PageHeader title={t('page.title')} subtitle={t('page.intro')} />
      {openedAlert && <OpenedAlertNote key={openedAlert} alert={openedAlert} />}
      <CropAlerts />
      {wantsPlot && plots.isLoading ? (
        <p role="status" className={styles.loading}>
          {t('place.loading')}
        </p>
      ) : (
        <>
          <Card>
            <div className={styles.chooser}>
              {plots.isError && !plots.data && (
                <LoadError
                  title={t('place.plotsFailed')}
                  error={plots.error}
                  onRetry={() => void plots.refetch()}
                />
              )}
              <PlaceChooser
                value={choice}
                plots={plots.data ?? []}
                farms={farms.data ?? []}
                onChange={choose}
              />
              {choice === 'district' && (
                <DistrictSelect
                  label={t('page.district')}
                  value={district ? String(district.id) : ''}
                  onChange={(event) => chooseDistrict(event.target.value)}
                />
              )}
              {wantsMap && <MapPlaceForm point={mapPoint} onChoose={setMapPoint} />}
            </div>
          </Card>
          {warningsDistrict != null && (
            <WarningBanner key={warningsDistrict} districtId={warningsDistrict} />
          )}
          {warningsNeedDistrict && <p>{t('warnings.chooseDistrict')}</p>}
          {place && <h2 className={styles.place}>{placeTitle()}</h2>}
          <OldDataNotice queries={[forecast]} />
          {content()}
        </>
      )}
    </div>
  )

  function chosenPlace(): WeatherPlace | undefined {
    if (wantsMap) return mapPoint && { kind: 'map', point: mapPoint }
    if (plot?.id !== undefined) return { kind: 'plot', id: plot.id }
    return district?.id === undefined ? undefined : { kind: 'district', id: district.id }
  }

  function placeTitle() {
    if (wantsMap) return t('place.mapTitle')
    if (plot) return t('place.plotTitle', { plot: plot.name })
    return district && t('result.title', { district: nameIn(district, i18n.language) })
  }

  function content() {
    // The names of the districts are only needed to choose one
    const needed = choice === 'district' ? [districts, forecast] : [forecast]
    const failed = needed.find((query) => query.isError && (!query.data || isNoAccess(query.error)))
    if (failed) {
      return <LoadError error={failed.error} onRetry={() => void failed.refetch()} />
    }
    if ((choice === 'district' && districts.isPending) || forecast.isLoading) {
      return (
        <p role="status" className={styles.loading}>
          {t('state.loading')}
        </p>
      )
    }
    if (wantsMap && !place) {
      return <EmptyState title={t('map.chooseTitle')} text={t('map.chooseText')} />
    }
    if (!forecast.data) {
      return <EmptyState title={t('state.chooseTitle')} text={t('state.chooseText')} />
    }
    const town = districts.data?.find((item) => item.id === forecast.data?.districtId)
    return (
      <>
        <PlotPlaceNote place={forecast.data.place} districtName={nameIn(town, i18n.language)} />
        <ForecastResult forecast={forecast.data} />
      </>
    )
  }
}

type LoadErrorProps = {
  /** What could not be loaded, when it is not the forecast */
  title?: string
  error: unknown
  onRetry: () => void
}

function LoadError({ title, error, onRetry }: Readonly<LoadErrorProps>) {
  const { t } = useTranslation('weather')
  const status = error instanceof ApiError ? error.status : undefined

  if (status === 401 || status === 403) {
    return (
      <Alert tone="error" title={t('state.noAccessTitle')}>
        {t('state.noAccessText')}
      </Alert>
    )
  }
  if (status === 404 || status === 429) {
    const reason = status === 404 ? 'gone' : 'tooMany'
    return (
      <Alert tone="error" title={t(`state.${reason}Title`)}>
        {t(`state.${reason}Text`)}
      </Alert>
    )
  }
  // 503: our server works, but the weather service does not, so "check your internet" is wrong
  const serviceDown = status === 503
  return (
    <div className={styles.error}>
      <Alert tone="error" title={title ?? t(serviceDown ? 'state.downTitle' : 'state.errorTitle')}>
        {t(serviceDown ? 'state.downText' : 'state.errorText')}
      </Alert>
      <Button variant="secondary" onClick={onRetry}>
        {t('state.retry')}
      </Button>
    </div>
  )
}
