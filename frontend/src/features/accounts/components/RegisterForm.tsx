import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input, Select } from '../../../components/ui'
import { nameIn, sortByName } from '../../../lib/names'
import { usePreferencesStore } from '../../../stores/preferences'
import { useRegister, useRegisterFormOptions } from '../api/registration'
import { registerSchema, type ErrorKey, type RegisterFormValues } from '../schemas/registerSchema'
import styles from './RegisterForm.module.css'

const FIELDS = ['fullName', 'email', 'password', 'districtId'] as const

/** The field problems a 400 answer lists; none for any other failure. */
function invalidFields(error: unknown): { field?: string }[] {
  if (!(error instanceof ApiError) || error.code !== 'VALIDATION_FAILED') {
    return []
  }
  return (error.body as { errors?: { field?: string }[] } | null)?.errors ?? []
}

/**
 * Farmer sign-up (ATC-001): name, email, password and the farm's district. The language is
 * the one the farmer is already using. After the account is made, the sign-in page opens.
 */
export function RegisterForm() {
  const { t, i18n } = useTranslation('accounts')
  const navigate = useNavigate()
  const language = usePreferencesStore((state) => state.language)
  const lists = useRegisterFormOptions()
  const register = useRegister()
  const [showPassword, setShowPassword] = useState(false)
  const {
    register: field,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { fullName: '', email: '', password: '', districtId: '' },
  })

  const onSubmit = handleSubmit((values) => {
    register.mutate(
      {
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
        districtId: Number(values.districtId),
        // The ER diagram keeps language codes upper case (SI, TA, EN); the UI stores them lower case
        preferredLanguage: language.toUpperCase() as 'SI' | 'TA' | 'EN',
      },
      {
        onSuccess: () => void navigate('/sign-in?registered=1'),
        onError: (error) => {
          if (error instanceof ApiError && error.status === 409) {
            setError('email', { message: 'emailTaken' })
          } else {
            for (const invalid of invalidFields(error)) {
              const name = FIELDS.find((known) => known === invalid.field) ?? 'fullName'
              setError(name, { message: 'serverInvalid' })
            }
          }
        },
      },
    )
  })

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as ErrorKey}`) : undefined
  // Shown once under the form: field problems are on the fields. A 400 without field problems
  // still needs a message, or the farmer sees nothing happen.
  const otherFailure =
    register.isError &&
    !(register.error instanceof ApiError && register.error.status === 409) &&
    invalidFields(register.error).length === 0

  const districts = sortByName(lists.data?.districts ?? [], i18n.language)

  return (
    <Card className={styles.card}>
      {lists.isError && <Alert tone="error">{t('errors.listsError')}</Alert>}
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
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
        <div className={styles.password}>
          <Input
            type={showPassword ? 'text' : 'password'}
            label={t('register.password')}
            hint={t('register.passwordHint')}
            autoComplete="new-password"
            error={errorText(errors.password?.message)}
            {...field('password')}
          />
          <Button
            variant="secondary"
            className={styles.toggle}
            aria-pressed={showPassword}
            onClick={() => setShowPassword((shown) => !shown)}
          >
            {showPassword ? t('register.hidePassword') : t('register.showPassword')}
          </Button>
        </div>
        <Select
          label={t('register.district')}
          disabled={lists.isPending || lists.isError}
          error={errorText(errors.districtId?.message)}
          {...field('districtId')}
        >
          <option value="">{t('register.choose')}</option>
          {districts.map((district) => (
            <option key={district.id} value={district.id}>
              {nameIn(district, i18n.language)}
            </option>
          ))}
        </Select>
        {otherFailure && <Alert tone="error">{t('errors.saveFailed')}</Alert>}
        <Button
          type="submit"
          withIcon
          fullWidth
          disabled={register.isPending || lists.isPending || lists.isError}
        >
          {register.isPending ? t('register.sending') : t('register.submit')}
        </Button>
      </form>
    </Card>
  )
}
