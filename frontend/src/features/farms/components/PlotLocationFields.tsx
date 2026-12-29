import type { FieldErrors, UseFormRegister, UseFormSetValue, UseFormTrigger } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { LocationFields } from '../../../components/map/LocationFields'
import type { PlotFormValues } from '../schemas/farmSchemas'
import { errorText } from './farmText'

type PlotLocationFieldsProps = {
  latitude: string
  longitude: string
  register: UseFormRegister<PlotFormValues>
  setValue: UseFormSetValue<PlotFormValues>
  trigger: UseFormTrigger<PlotFormValues>
  errors: FieldErrors<PlotFormValues>
}

/** Where the plot is (ATC-011), optional. */
export function PlotLocationFields({
  latitude,
  longitude,
  register,
  setValue,
  trigger,
  errors,
}: Readonly<PlotLocationFieldsProps>) {
  const { t } = useTranslation('farms')

  // Both values first, then both checks: checked one by one, the first field would be checked
  // against the old value of the other and keep "Enter both numbers" (ATC-011)
  const change = (nextLatitude: string, nextLongitude: string) => {
    setValue('latitude', nextLatitude, { shouldDirty: true })
    setValue('longitude', nextLongitude, { shouldDirty: true })
    void trigger(['latitude', 'longitude'])
  }

  return (
    <LocationFields
      legend={t('plotForm.location')}
      hint={t('plotForm.locationHint')}
      mapLabel={t('plotForm.mapLabel')}
      mapUnavailable={t('plotForm.mapUnavailable')}
      removeLabel={t('plotForm.removeLocation')}
      latitude={{
        label: t('plotForm.latitude'),
        hint: t('plotForm.latitudeHint'),
        value: latitude,
        error: errorText(t, errors.latitude?.message),
        field: register('latitude'),
      }}
      longitude={{
        label: t('plotForm.longitude'),
        hint: t('plotForm.longitudeHint'),
        value: longitude,
        error: errorText(t, errors.longitude?.message),
        field: register('longitude'),
      }}
      onChange={change}
    />
  )
}
