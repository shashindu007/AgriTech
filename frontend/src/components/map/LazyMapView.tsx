import type { ComponentProps } from 'react'
import { useTranslation } from 'react-i18next'
import { LazyPart } from '../status/LazyPart'
import type { MapView } from './MapView'
import styles from './MapView.module.css'

/**
 * MapView for pages that show it only sometimes: the map code (Leaflet, 45 KB) is downloaded when
 * the map appears (ATC-104).
 */
export function LazyMapView(props: Readonly<ComponentProps<typeof MapView>>) {
  const { t } = useTranslation()
  return (
    <LazyPart
      name="map"
      download={() => import('./MapView')}
      // An empty box of the same size, so the form does not jump
      waiting={<div className={styles.map} />}
      failedTitle={t('map.unavailableTitle')}
      failedText={props.unavailableText ?? t('map.unavailableText')}
    >
      {({ MapView }) => <MapView {...props} />}
    </LazyPart>
  )
}
