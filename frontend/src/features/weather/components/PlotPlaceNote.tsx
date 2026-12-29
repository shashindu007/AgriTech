import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert } from '../../../components/ui'
import type { Forecast } from '../api/queries'

type PlotPlaceNoteProps = {
  place: Forecast['place']
  /** In the screen's language; empty when the districts are not loaded */
  districtName: string
}

/** Says so when the forecast of a plot is really for another place (ATC-031). */
export function PlotPlaceNote({ place, districtName }: Readonly<PlotPlaceNoteProps>) {
  const { t } = useTranslation('weather')
  if (place?.plotId == null || place.kind === 'PLOT') return null

  return (
    <Alert title={t('place.notOwnTitle')}>
      <p>
        {place.kind === 'FARM_PLOT'
          ? t('place.otherPlot', { plot: place.plotName, other: place.locationPlotName })
          : districtName
            ? t('place.town', { plot: place.plotName, district: districtName })
            : t('place.someTown', { plot: place.plotName })}
      </p>
      <Link to="/farm">{t('place.add')}</Link>
    </Alert>
  )
}
