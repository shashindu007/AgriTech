import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Alert, Button, Input } from '../../../components/ui'
import { useSaveBuyerProfile, type BuyerProfile } from '../api/buyerProfile'
import { useRegisterFormOptions } from '../api/registration'
import {
  buyerProfileSchema,
  type BuyerProfileFormValues,
  type ErrorKey,
} from '../schemas/registerSchema'
import styles from './AccountForm.module.css'
import { DistrictField } from './DistrictField'
import { invalidFields } from './serverFields'

const FIELDS = ['fullName', 'businessName', 'districtId', 'phone'] as const

type BuyerProfileFormProps = {
  /** The name of the account, for a buyer who has no profile yet */
  accountName: string
  profile: BuyerProfile | null
  onDone: () => void
  /** Left out when there is nothing to go back to */
  onCancel?: () => void
}

/** Change the buyer's own details (ATC-007). */
export function BuyerProfileForm({
  accountName,
  profile,
  onDone,
  onCancel,
}: Readonly<BuyerProfileFormProps>) {
  const { t } = useTranslation('accounts')
  const lists = useRegisterFormOptions()
  const save = useSaveBuyerProfile()
  const details = profile?.profile
  const {
    register: field,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<BuyerProfileFormValues>({
    resolver: zodResolver(buyerProfileSchema),
    // The drop-down has no options before the list is there, so the district is set again then
    values: {
      fullName: profile?.fullName ?? accountName,
      businessName: details?.businessName ?? '',
      districtId: lists.data && details?.districtId ? String(details.districtId) : '',
      phone: details?.phone ?? '',
    },
    resetOptions: { keepDirtyValues: true },
  })

  const onSubmit = handleSubmit((values) => {
    save.mutate(
      {
        fullName: values.fullName.trim(),
        profile: {
          businessName: values.businessName.trim() || undefined,
          districtId: Number(values.districtId),
          phone: values.phone.trim() || undefined,
        },
      },
      {
        onSuccess: onDone,
        onError: (error) => {
          for (const invalid of invalidFields(error)) {
            const name = FIELDS.find((known) => known === invalid) ?? 'fullName'
            setError(name, { message: 'serverInvalid' })
          }
        },
      },
    )
  })

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as ErrorKey}`) : undefined

  return (
    <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
      {lists.isError && <Alert tone="error">{t('errors.listsError')}</Alert>}
      {profile?.verification?.status === 'APPROVED' && (
        <Alert tone="warning">{t('buyer.nameChangeWarning')}</Alert>
      )}
      <Input
        label={t('register.fullName')}
        autoComplete="name"
        maxLength={100}
        error={errorText(errors.fullName?.message)}
        {...field('fullName')}
      />
      <Input
        label={t('buyer.businessName')}
        autoComplete="organization"
        maxLength={100}
        error={errorText(errors.businessName?.message)}
        {...field('businessName')}
      />
      <DistrictField
        label={t('buyer.district')}
        error={errorText(errors.districtId?.message)}
        {...field('districtId')}
      />
      <Input
        type="tel"
        label={t('buyer.phone')}
        hint={t('buyer.phoneHint')}
        autoComplete="tel"
        error={errorText(errors.phone?.message)}
        {...field('phone')}
      />
      {save.isError && invalidFields(save.error).length === 0 && (
        <Alert tone="error">{t('errors.profileNotSaved')}</Alert>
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
