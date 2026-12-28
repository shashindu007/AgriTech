import { lazy, Suspense, type ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'
import { Alert } from '../ui'
import type { MapView } from './MapView'
import styles from './MapView.module.css'

type MapViewProps = ComponentProps<typeof MapView>

/** The map could not be downloaded: the form around it must stay, with what was typed. */
function MapNotDownloaded({ unavailableText }: Readonly<MapViewProps>) {
  const { t } = useTranslation()
  return (
    <Alert title={t('map.unavailableTitle')}>
      <p>{unavailableText ?? t('map.unavailableText')}</p>
    </Alert>
  )
}

const DownloadedMap = lazy<typeof MapView>(() =>
  import('./MapView').then(
    (module) => ({ default: module.MapView }),
    () => ({ default: MapNotDownloaded }),
  ),
)

/**
 * MapView for pages that show it only sometimes: the map code (Leaflet, 45 KB) is downloaded when
 * the map appears, not with the page (ATC-104).
 */
export function LazyMapView(props: Readonly<MapViewProps>) {
  return (
    // An empty box of the same size, so the form does not jump
    <Suspense fallback={<div className={styles.map} />}>
      <DownloadedMap {...props} />
    </Suspense>
  )
}
