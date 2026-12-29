import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Input, Textarea } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import { markRefusedFields } from '../../../lib/refusedFields'
import { useSaveFarmerProfile, type FarmerProfile } from '../api/farmerProfile'
import { useRegisterFormOptions } from '../api/registration'
import {
  farmerProfileSchema,
  type FarmerErrorKey,
  type FarmerProfileValues,
} from '../schemas/farmerProfileSchema'
import styles from './AccountForm.module.css'
import { DistrictField } from './DistrictField'
import { invalidFields, isNameLocked } from './serverFields'

const FIELDS = ['fullName', 'districtId', 'village', 'phone', 'farmingSince', 'about'] as const

type FarmerProfileFormProps = {
  /** The name of the account, for a farmer who has no profile yet */
  accountName: string
  profile: FarmerProfile | null
  onDone: () => void
  /** Left out when there is nothing to go back to */
  onCancel?: () => void
}

const optional = (text: string) => text.trim() || undefined

/** Change the farmer's own details (ATC-004). Only the name and the district are needed. */
export function FarmerProfileForm({
  accountName,
  profile,
  onDone,
  onCancel,
}: Readonly<FarmerProfileFormProps>) {
  const { t } = useTranslation('accounts')
  const lists = useRegisterFormOptions()
  const save = useSaveFarmerProfile()
  const details = profile?.profile
  const thisYear = Number(todayInSriLanka().slice(0, 4))
  const {
    register: field,
    handleSubmit,
    setError,
    getFieldState,
    formState: { errors },
  } = useForm<FarmerProfileValues>({
    resolver: zodResolver(farmerProfileSchema(thisYear)),
    // The drop-down has no options before the list is there, so the district is set again then
    values: {
      fullName: profile?.fullName ?? accountName,
      districtId: lists.data && details?.districtId ? String(details.districtId) : '',
      village: details?.village ?? '',
      phone: details?.phone ?? '',
      farmingSince: details?.farmingSince ? String(details.farmingSince) : '',
      about: details?.about ?? '',
    },
    resetOptions: { keepDirtyValues: true },
  })

  const onSubmit = handleSubmit((values) => {
    save.mutate(
      {
        fullName: values.fullName.trim(),
        profile: {
          districtId: Number(values.districtId),
          village: optional(values.village),
          phone: optional(values.phone),
          farmingSince: values.farmingSince.trim() ? Number(values.farmingSince) : undefined,
          about: optional(values.about),
        },
      },
      {
        onSuccess: onDone,
        onError: (error) => {
          const names = invalidFields(error).map(
            (invalid) => FIELDS.find((known) => known === invalid) ?? 'fullName',
          )
          markRefusedFields({ setError, getFieldState }, names, 'serverInvalid')
        },
      },
    )
  })

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as FarmerErrorKey}`, { year: thisYear }) : undefined

  return (
    <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      {lists.isError && <Alert tone="error">{t('errors.listsError')}</Alert>}
      {profile?.verification?.status === 'APPROVED' && (
        <Alert tone="warning">{t('farmer.changeWarning')}</Alert>
      )}
      <Input
        label={t('register.fullName')}
        autoComplete="name"
        maxLength={100}
        error={errorText(errors.fullName?.message)}
        {...field('fullName')}
      />
      <DistrictField
        label={t('register.district')}
        error={errorText(errors.districtId?.message)}
        {...field('districtId')}
      />
      <Input
        label={t('farmer.village')}
        autoComplete="address-level3"
        maxLength={100}
        error={errorText(errors.village?.message)}
        {...field('village')}
      />
      <Input
        type="tel"
        label={t('farmer.phone')}
        hint={t('farmer.privateHint')}
        autoComplete="tel"
        inputMode="tel"
        error={errorText(errors.phone?.message)}
        {...field('phone')}
      />
      <Input
        label={t('farmer.farmingSince')}
        hint={t('farmer.farmingSinceHint')}
        inputMode="numeric"
        maxLength={4}
        error={errorText(errors.farmingSince?.message)}
        {...field('farmingSince')}
      />
      <Textarea
        label={t('farmer.about')}
        hint={t('farmer.aboutHint')}
        rows={3}
        maxLength={500}
        error={errorText(errors.about?.message)}
        {...field('about')}
      />
      {save.isError && invalidFields(save.error).length === 0 && (
        <Alert tone="error">
          {t(isNameLocked(save.error) ? 'errors.nameLocked' : 'errors.profileNotSaved')}
        </Alert>
      )}
      <div className={styles.buttons}>
        <Button type="submit" disabled={save.isPending || !lists.data}>
          {save.isPending ? t('buyer.saving') : t('buyer.save')}
        </Button>
        {onCancel && (
          <Button variant="secondary" disabled={save.isPending} onClick={onCancel}>
            {t('buyer.cancel')}
          </Button>
        )}
      </div>
    </form>
  )
}
