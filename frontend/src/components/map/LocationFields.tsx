import type { UseFormRegisterReturn } from 'react-hook-form'
import { pointOf } from '../../lib/coordinates'
import { Button, Input } from '../ui'
import { LazyMapView } from './LazyMapView'
import styles from './LocationFields.module.css'
import { SRI_LANKA_CENTER, SRI_LANKA_ZOOM } from './mapSettings'

/** Close enough to see single fields and houses */
const PLACE_ZOOM = 16

/** 6 decimals is about 10 cm, more than a phone or a finger can measure */
const DECIMALS = 6

type Coordinate = {
  label: string
  hint: string
  /** What is typed now */
  value: string
  error?: string
  /** Connects the field to the form around it */
  field: UseFormRegisterReturn
}

type LocationFieldsProps = {
  legend: string
  hint: string
  /** Says what the map is for, for screen readers */
  mapLabel: string
  /** What the user can do when the map cannot be shown */
  mapUnavailable: string
  removeLabel: string
  latitude: Coordinate
  longitude: Coordinate
  /** Both values at once, so the form checks them together; two empty texts remove the place */
  onChange: (latitude: string, longitude: string) => void
}

/**
 * A place, optional: tap the map or type the coordinates. Both change the same two fields, so the
 * pin always shows what will be saved.
 */
export function LocationFields({
  legend,
  hint,
  mapLabel,
  mapUnavailable,
  removeLabel,
  latitude,
  longitude,
  onChange,
}: Readonly<LocationFieldsProps>) {
  const pin = pointOf(latitude.value, longitude.value)

  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{legend}</legend>
      <p className={styles.hint}>{hint}</p>
      <LazyMapView
        label={mapLabel}
        center={pin ?? SRI_LANKA_CENTER}
        zoom={pin ? PLACE_ZOOM : SRI_LANKA_ZOOM}
        pin={pin}
        unavailableText={mapUnavailable}
        onPick={({ lat, lng }) => onChange(lat.toFixed(DECIMALS), lng.toFixed(DECIMALS))}
      />
      <div className={styles.pair}>
        {[latitude, longitude].map(({ label, hint: example, error, field }) => (
          <Input
            key={field.name}
            label={label}
            hint={example}
            inputMode="decimal"
            autoComplete="off"
            error={error}
            {...field}
          />
        ))}
      </div>
      {(latitude.value || longitude.value) && (
        <Button variant="secondary" className={styles.remove} onClick={() => onChange('', '')}>
          {removeLabel}
        </Button>
      )}
    </fieldset>
  )
}
