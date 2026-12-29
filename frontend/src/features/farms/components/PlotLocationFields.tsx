import type { FieldErrors, UseFormRegister, UseFormSetValue, UseFormTrigger } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { LazyMapView } from '../../../components/map/LazyMapView'
import { SRI_LANKA_CENTER, SRI_LANKA_ZOOM, type LatLng } from '../../../components/map/mapSettings'
import { Button, Input } from '../../../components/ui'
import { coordinateProblem, type PlotFormValues } from '../schemas/farmSchemas'
import { errorText } from './farmText'
import styles from './FarmForms.module.css'

/** Close enough to see single fields */
const FIELD_ZOOM = 16

/** 6 decimals is about 10 cm, more than a phone or a finger can measure */
const DECIMALS = 6

type PlotLocationFieldsProps = {
  latitude: string
  longitude: string
  register: UseFormRegister<PlotFormValues>
  setValue: UseFormSetValue<PlotFormValues>
  trigger: UseFormTrigger<PlotFormValues>
  errors: FieldErrors<PlotFormValues>
}

/**
 * Where the plot is (ATC-011), optional: tap the map or type the coordinates. Both change the
 * same two fields, so the pin always shows what will be saved.
 */
export function PlotLocationFields({
  latitude,
  longitude,
  register,
  setValue,
  trigger,
  errors,
}: Readonly<PlotLocationFieldsProps>) {
  const { t } = useTranslation('farms')
  const pin = pointOf(latitude, longitude)

  // Both values first, then both checks: checked one by one, the first field would be checked
  // against the old value of the other and keep "Enter both numbers" (ATC-011)
  const change = (nextLatitude: string, nextLongitude: string) => {
    setValue('latitude', nextLatitude, { shouldDirty: true })
    setValue('longitude', nextLongitude, { shouldDirty: true })
    void trigger(['latitude', 'longitude'])
  }

  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{t('plotForm.location')}</legend>
      <p className={styles.groupHint}>{t('plotForm.locationHint')}</p>
      <LazyMapView
        label={t('plotForm.mapLabel')}
        center={pin ?? SRI_LANKA_CENTER}
        zoom={pin ? FIELD_ZOOM : SRI_LANKA_ZOOM}
        pin={pin}
        unavailableText={t('plotForm.mapUnavailable')}
        onPick={({ lat, lng }) => change(lat.toFixed(DECIMALS), lng.toFixed(DECIMALS))}
      />
      <div className={styles.pair}>
        <Input
          label={t('plotForm.latitude')}
          hint={t('plotForm.latitudeHint')}
          inputMode="decimal"
          autoComplete="off"
          error={errorText(t, errors.latitude?.message)}
          {...register('latitude')}
        />
        <Input
          label={t('plotForm.longitude')}
          hint={t('plotForm.longitudeHint')}
          inputMode="decimal"
          autoComplete="off"
          error={errorText(t, errors.longitude?.message)}
          {...register('longitude')}
        />
      </div>
      {(latitude || longitude) && (
        <Button variant="secondary" className={styles.start} onClick={() => change('', '')}>
          {t('plotForm.removeLocation')}
        </Button>
      )}
    </fieldset>
  )
}

/** The point as typed, or undefined while it is not yet a place in Sri Lanka. */
function pointOf(latitude: string, longitude: string): LatLng | undefined {
  const complete =
    latitude.trim() !== '' &&
    longitude.trim() !== '' &&
    !coordinateProblem('latitude', latitude, longitude) &&
    !coordinateProblem('longitude', longitude, latitude)
  return complete ? { lat: Number(latitude), lng: Number(longitude) } : undefined
}
