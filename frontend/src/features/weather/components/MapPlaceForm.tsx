import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { LazyMapView } from '../../../components/map/LazyMapView'
import {
  SRI_LANKA_BOX,
  SRI_LANKA_CENTER,
  SRI_LANKA_ZOOM,
  type LatLng,
} from '../../../components/map/mapSettings'
import { Button, Input } from '../../../components/ui'
import styles from './MapPlaceForm.module.css'

/** Close enough to see villages */
const PLACE_ZOOM = 12

/** About 100 m. The server also rounds to this: weather needs no exact place. */
const DECIMALS = 3

type MapPlaceFormProps = {
  /** The place that is shown now */
  point: LatLng | undefined
  onChoose: (point: LatLng) => void
}

/**
 * Choose a place for the weather (ATC-031): tap the map or type the coordinates. It asks for the
 * forecast only after the button, because a farmer may tap a few times to find the place.
 */
export function MapPlaceForm({ point, onChoose }: Readonly<MapPlaceFormProps>) {
  const { t } = useTranslation('weather')
  const [latitude, setLatitude] = useState(point ? String(point.lat) : '')
  const [longitude, setLongitude] = useState(point ? String(point.lng) : '')
  const [checked, setChecked] = useState(false)

  const latitudeOk = isIn(SRI_LANKA_BOX.latitude, latitude)
  const longitudeOk = isIn(SRI_LANKA_BOX.longitude, longitude)
  const pin =
    latitudeOk && longitudeOk ? { lat: Number(latitude), lng: Number(longitude) } : undefined

  const submit = (event: FormEvent) => {
    event.preventDefault()
    setChecked(true)
    if (pin) onChoose(pin)
  }

  return (
    <form noValidate className={styles.form} onSubmit={submit}>
      <p className={styles.hint}>{t('map.hint')}</p>
      <LazyMapView
        label={t('map.label')}
        center={pin ?? SRI_LANKA_CENTER}
        zoom={pin ? PLACE_ZOOM : SRI_LANKA_ZOOM}
        pin={pin}
        onPick={({ lat, lng }) => {
          setLatitude(lat.toFixed(DECIMALS))
          setLongitude(lng.toFixed(DECIMALS))
        }}
      />
      <div className={styles.pair}>
        <Input
          label={t('map.latitude')}
          hint={t('map.latitudeHint')}
          inputMode="decimal"
          autoComplete="off"
          value={latitude}
          error={checked && !latitudeOk ? t('map.latitudeRange') : undefined}
          onChange={(event) => setLatitude(event.target.value)}
        />
        <Input
          label={t('map.longitude')}
          hint={t('map.longitudeHint')}
          inputMode="decimal"
          autoComplete="off"
          value={longitude}
          error={checked && !longitudeOk ? t('map.longitudeRange') : undefined}
          onChange={(event) => setLongitude(event.target.value)}
        />
      </div>
      <Button type="submit" className={styles.show}>
        {t('map.show')}
      </Button>
    </form>
  )
}

function isIn({ min, max }: Readonly<{ min: number; max: number }>, text: string): boolean {
  const value = text.trim()
  return /^\d+(\.\d+)?$/.test(value) && Number(value) >= min && Number(value) <= max
}
