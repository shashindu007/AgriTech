import type { UseFormRegisterReturn } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Input } from '../../../components/ui'
import type { AccountKind, ProfileFieldName } from '../schemas/registerSchema'
import { DistrictField } from './DistrictField'

type ProfileFieldsProps = {
  kind: AccountKind
  /** register of React Hook Form */
  field: (name: ProfileFieldName) => UseFormRegisterReturn
  error: (name: ProfileFieldName) => string | undefined
}

const DISTRICT_LABEL = {
  FARMER: 'register.district',
  BUYER: 'buyer.district',
  DEALER: 'profileFields.dealerDistrict',
  OFFICER: 'profileFields.officerDistrict',
} as const

/** The fields that only this kind of account has, the same at sign-up and when changing them. */
export function ProfileFields({ kind, field, error }: Readonly<ProfileFieldsProps>) {
  const { t } = useTranslation('accounts')
  return (
    <>
      {(kind === 'BUYER' || kind === 'DEALER') && (
        <Input
          label={kind === 'BUYER' ? t('buyer.businessName') : t('profileFields.dealerBusinessName')}
          autoComplete="organization"
          maxLength={100}
          error={error('businessName')}
          {...field('businessName')}
        />
      )}
      {kind === 'DEALER' && (
        <Input
          label={t('profileFields.registrationNumber')}
          autoComplete="off"
          maxLength={50}
          error={error('registrationNumber')}
          {...field('registrationNumber')}
        />
      )}
      {kind === 'OFFICER' && (
        <Input
          label={t('profileFields.officerNumber')}
          autoComplete="off"
          maxLength={50}
          error={error('officerNumber')}
          {...field('officerNumber')}
        />
      )}
      <DistrictField
        label={t(DISTRICT_LABEL[kind])}
        error={error('districtId')}
        {...field('districtId')}
      />
      {kind === 'OFFICER' && (
        <Input
          label={t('profileFields.serviceArea')}
          hint={t('profileFields.serviceAreaHint')}
          autoComplete="off"
          maxLength={100}
          error={error('serviceArea')}
          {...field('serviceArea')}
        />
      )}
      {kind !== 'FARMER' && (
        <Input
          type="tel"
          label={t('buyer.phone')}
          hint={t('buyer.phoneHint')}
          autoComplete="tel"
          error={error('phone')}
          {...field('phone')}
        />
      )}
    </>
  )
}
