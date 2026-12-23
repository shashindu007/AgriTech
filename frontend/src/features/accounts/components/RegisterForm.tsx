import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input } from '../../../components/ui'
import { usePreferencesStore } from '../../../stores/preferences'
import {
  useRegister,
  useRegisterFormOptions,
  type NewAccount,
  type NewUser,
} from '../api/registration'
import {
  registerSchemas,
  type AccountKind,
  type ErrorKey,
  type RegisterFormValues,
} from '../schemas/registerSchema'
import styles from './AccountForm.module.css'
import { DistrictField } from './DistrictField'
import { KindChoice } from './KindChoice'
import { PasswordField } from './PasswordField'
import { invalidFields } from './serverFields'

const FIELDS = ['fullName', 'email', 'password', 'districtId', 'businessName', 'phone'] as const

/** What the server needs for this kind of account */
function newUser(kind: AccountKind, values: RegisterFormValues, language: string): NewUser {
  const account: NewAccount = {
    fullName: values.fullName.trim(),
    email: values.email.trim(),
    password: values.password,
    // The ER diagram keeps language codes upper case (SI, TA, EN); the UI stores them lower case
    preferredLanguage: language.toUpperCase() as 'SI' | 'TA' | 'EN',
  }
  const districtId = Number(values.districtId)
  if (kind === 'FARMER') {
    return { kind, details: { ...account, districtId } }
  }
  const businessName = values.businessName.trim() || undefined
  const phone = values.phone.trim() || undefined
  return { kind, details: { account, profile: { businessName, districtId, phone } } }
}

/**
 * Sign-up (ATC-001, ATC-007): who you are, name, email, password and what this kind of account
 * needs. The language is the one the user is already using. After the account is made, the
 * sign-in page opens.
 */
export function RegisterForm() {
  const { t } = useTranslation('accounts')
  const navigate = useNavigate()
  const language = usePreferencesStore((state) => state.language)
  const [kind, setKind] = useState<AccountKind>('FARMER')
  const lists = useRegisterFormOptions()
  const register = useRegister()
  const {
    register: field,
    handleSubmit,
    setError,
    clearErrors,
    formState: { errors },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchemas[kind]),
    defaultValues: {
      fullName: '',
      email: '',
      password: '',
      districtId: '',
      businessName: '',
      phone: '',
    },
  })

  const onSubmit = handleSubmit((values) => {
    register.mutate(newUser(kind, values, language), {
      onSuccess: () => void navigate('/sign-in?registered=1'),
      onError: (error) => {
        if (error instanceof ApiError && error.status === 409) {
          setError('email', { message: 'emailTaken' })
        } else {
          for (const invalid of invalidFields(error)) {
            const name = FIELDS.find((known) => known === invalid) ?? 'fullName'
            setError(name, { message: 'serverInvalid' })
          }
        }
      },
    })
  })

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as ErrorKey}`) : undefined
  // Shown once under the form: field problems are on the fields. A 400 without field problems
  // still needs a message, or the user sees nothing happen.
  const otherFailure =
    register.isError &&
    !(register.error instanceof ApiError && register.error.status === 409) &&
    invalidFields(register.error).length === 0

  return (
    <Card className={styles.card}>
      {lists.isError && <Alert tone="error">{t('errors.listsError')}</Alert>}
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <KindChoice
          value={kind}
          disabled={register.isPending}
          onChange={(next) => {
            setKind(next)
            // The messages were about the fields of the other kind
            clearErrors()
          }}
        />
        <Input
          label={t('register.fullName')}
          autoComplete="name"
          maxLength={100}
          error={errorText(errors.fullName?.message)}
          {...field('fullName')}
        />
        <Input
          type="email"
          label={t('register.email')}
          hint={t('register.emailHint')}
          autoComplete="email"
          inputMode="email"
          error={errorText(errors.email?.message)}
          {...field('email')}
        />
        <PasswordField
          label={t('register.password')}
          hint={t('register.passwordHint')}
          autoComplete="new-password"
          error={errorText(errors.password?.message)}
          {...field('password')}
        />
        {kind === 'BUYER' && (
          <Input
            label={t('buyer.businessName')}
            autoComplete="organization"
            maxLength={100}
            error={errorText(errors.businessName?.message)}
            {...field('businessName')}
          />
        )}
        <DistrictField
          label={kind === 'FARMER' ? t('register.district') : t('buyer.district')}
          error={errorText(errors.districtId?.message)}
          {...field('districtId')}
        />
        {kind === 'BUYER' && (
          <Input
            type="tel"
            label={t('buyer.phone')}
            hint={t('buyer.phoneHint')}
            autoComplete="tel"
            error={errorText(errors.phone?.message)}
            {...field('phone')}
          />
        )}
        {otherFailure && <Alert tone="error">{t('errors.saveFailed')}</Alert>}
        <Button type="submit" withIcon fullWidth disabled={register.isPending || !lists.data}>
          {register.isPending ? t('register.sending') : t('register.submit')}
        </Button>
      </form>
    </Card>
  )
}
