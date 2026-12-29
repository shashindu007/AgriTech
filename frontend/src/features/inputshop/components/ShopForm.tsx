import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { LocationFields } from '../../../components/map/LocationFields'
import { Alert, Button, Card, Input, Textarea } from '../../../components/ui'
import { formatPhone } from '../../../lib/phone'
import { invalidFields, markRefusedFields } from '../../../lib/refusedFields'
import { useSaveShop, type ShopDetails } from '../api/shop'
import {
  MAX_DESCRIPTION,
  shopSchema,
  type ShopErrorKey,
  type ShopFormValues,
} from '../schemas/shopSchema'
import styles from './Shop.module.css'

const FIELDS = ['description', 'address', 'phone', 'openingHours', 'latitude', 'longitude'] as const

type ShopFormProps = {
  /** What is saved now, or null for a new shop */
  shop: ShopDetails | null
  onSaved: () => void
  /** Left out when there is nothing to go back to */
  onCancel?: () => void
}

/** The public details of a dealer's shop (ATC-077): address, contact, a few words and the place. */
export function ShopForm({ shop, onSaved, onCancel }: Readonly<ShopFormProps>) {
  const { t } = useTranslation('inputshop')
  const save = useSaveShop()
  const {
    register,
    handleSubmit,
    setError,
    getFieldState,
    setValue,
    trigger,
    control,
    formState: { errors },
  } = useForm<ShopFormValues>({
    resolver: zodResolver(shopSchema),
    defaultValues: {
      description: shop?.description ?? '',
      address: shop?.address ?? '',
      phone: shop ? formatPhone(shop.phone) : '',
      openingHours: shop?.openingHours ?? '',
      latitude: String(shop?.location?.latitude ?? ''),
      longitude: String(shop?.location?.longitude ?? ''),
    },
  })
  const [latitude, longitude] = useWatch({ control, name: ['latitude', 'longitude'] })

  const onSubmit = handleSubmit((values) => {
    save.mutate(
      {
        description: values.description.trim() || null,
        address: values.address.trim(),
        phone: values.phone.trim(),
        openingHours: values.openingHours.trim() || null,
        location:
          values.latitude.trim() === ''
            ? undefined
            : { latitude: Number(values.latitude), longitude: Number(values.longitude) },
      },
      {
        onSuccess: onSaved,
        onError: (error) => {
          const names = invalidFields(error).map(
            (invalid) => FIELDS.find((known) => known === invalid) ?? 'address',
          )
          markRefusedFields({ setError, getFieldState }, names, 'serverInvalid')
        },
      },
    )
  })

  const errorOf = (name: keyof ShopFormValues) => {
    const key = errors[name]?.message
    return key ? t(`errors.${key as ShopErrorKey}`) : undefined
  }

  // Both values first, then both checks, or the first field keeps "Enter both numbers"
  const changePlace = (nextLatitude: string, nextLongitude: string) => {
    setValue('latitude', nextLatitude, { shouldDirty: true })
    setValue('longitude', nextLongitude, { shouldDirty: true })
    void trigger(['latitude', 'longitude'])
  }

  return (
    <Card title={shop ? t('form.editTitle') : t('form.newTitle')} className={styles.card}>
      <p className={styles.text}>{t('form.public')}</p>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <Input
          label={t('form.address')}
          hint={t('form.addressHint')}
          autoComplete="street-address"
          maxLength={200}
          error={errorOf('address')}
          {...register('address')}
        />
        <div className={styles.pair}>
          <Input
            label={t('form.phone')}
            hint={t('form.phoneHint')}
            type="tel"
            autoComplete="tel"
            error={errorOf('phone')}
            {...register('phone')}
          />
          <Input
            label={t('form.openingHours')}
            hint={t('form.openingHoursHint')}
            autoComplete="off"
            maxLength={200}
            error={errorOf('openingHours')}
            {...register('openingHours')}
          />
        </div>
        <Textarea
          label={t('form.description')}
          hint={t('form.descriptionHint')}
          rows={4}
          maxLength={MAX_DESCRIPTION}
          error={errorOf('description')}
          {...register('description')}
        />
        <LocationFields
          legend={t('form.location')}
          hint={t('form.locationHint')}
          mapLabel={t('form.mapLabel')}
          mapUnavailable={t('form.mapUnavailable')}
          removeLabel={t('form.removeLocation')}
          latitude={{
            label: t('form.latitude'),
            hint: t('form.latitudeHint'),
            value: latitude,
            error: errorOf('latitude'),
            field: register('latitude'),
          }}
          longitude={{
            label: t('form.longitude'),
            hint: t('form.longitudeHint'),
            value: longitude,
            error: errorOf('longitude'),
            field: register('longitude'),
          }}
          onChange={changePlace}
        />
        {save.isError && invalidFields(save.error).length === 0 && (
          <Alert tone="error">{t('errors.notSaved')}</Alert>
        )}
        <div className={styles.buttons}>
          <Button type="submit" disabled={save.isPending}>
            {save.isPending ? t('form.saving') : t('form.save')}
          </Button>
          {onCancel && (
            <Button variant="secondary" disabled={save.isPending} onClick={onCancel}>
              {t('form.cancel')}
            </Button>
          )}
        </div>
      </form>
    </Card>
  )
}
