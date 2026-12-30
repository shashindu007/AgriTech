import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input } from '../../../components/ui'
import { usePreferencesStore } from '../../../stores/preferences'
import { markRefusedFields } from '../../../lib/refusedFields'
import {
  useRegister,
  useRegisterFormOptions,
  type NewAccount,
  type NewUser,
} from '../api/registration'
import {
  EMPTY_PROFILE,
  registerSchemas,
  type AccountKind,
  type ErrorKey,
  type RegisterFormValues,
} from '../schemas/registerSchema'
import styles from './AccountForm.module.css'
import { KindChoice } from './KindChoice'
import { PasswordField } from './PasswordField'
import { ProfileFields } from './ProfileFields'
import { buyerDetails, dealerDetails, officerDetails } from './profileValues'
import { invalidFields } from './serverFields'
import { isTooMany } from './tooMany'

const FIELDS = [
  'fullName',
  'email',
  'password',
  'districtId',
  'businessName',
  'registrationNumber',
  'officerNumber',
  'serviceArea',
  'phone',
] as const

/** An administrator approves these accounts first (ATC-008) */
const needsApproval = (kind: AccountKind) => kind === 'DEALER' || kind === 'OFFICER'

/** What the server needs for this kind of account */
function newUser(kind: AccountKind, values: RegisterFormValues, language: string): NewUser {
  const account: NewAccount = {
    fullName: values.fullName.trim(),
    email: values.email.trim(),
    password: values.password,
    // The ER diagram keeps language codes upper case (SI, TA, EN); the UI stores them lower case
    preferredLanguage: language.toUpperCase() as 'SI' | 'TA' | 'EN',
  }
  switch (kind) {
    case 'FARMER':
      return { kind, details: { ...account, districtId: Number(values.districtId) } }
    case 'BUYER':
      return { kind, details: { account, profile: buyerDetails(values) } }
    case 'DEALER':
      return { kind, details: { account, profile: dealerDetails(values) } }
    case 'OFFICER':
      return { kind, details: { account, profile: officerDetails(values) } }
  }
}

/**
 * Sign-up (ATC-001, ATC-007, ATC-008): who you are, name, email, password and what this kind of
 * account needs. The language is the one the user is already using. After the account is made,
 * the sign-in page opens.
 */
export function RegisterForm() {
  const { t } = useTranslation('accounts')
  const navigate = useNavigate()
  const language = usePreferencesStore((state) => state.language)
  const [kind, setKind] = useState<AccountKind>('FARMER')
  const lists = useRegisterFormOptions()
  const register = useRegister()
  // Also after the answer, while the sign-in page is downloaded: a second tap would be refused
  const sending = register.isPending || register.isSuccess
  const {
    register: field,
    handleSubmit,
    setError,
    getFieldState,
    clearErrors,
    formState: { errors },
  } = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchemas[kind]),
    defaultValues: { fullName: '', email: '', password: '', ...EMPTY_PROFILE },
  })

  const onSubmit = handleSubmit((values) => {
    register.mutate(newUser(kind, values, language), {
      onSuccess: () =>
        void navigate(`/sign-in?registered=${needsApproval(kind) ? 'waiting' : '1'}`),
      onError: (error) => {
        if (error instanceof ApiError && error.status === 409) {
          markRefusedFields({ setError, getFieldState }, ['email'], 'emailTaken')
        } else {
          const names = invalidFields(error).map(
            (invalid) => FIELDS.find((known) => known === invalid) ?? 'fullName',
          )
          markRefusedFields({ setError, getFieldState }, names, 'serverInvalid')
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
          disabled={sending}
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
        <ProfileFields
          kind={kind}
          field={field}
          error={(name) => errorText(errors[name]?.message)}
        />
        {needsApproval(kind) && <Alert tone="warning">{t('register.approvalNeeded')}</Alert>}
        {otherFailure && (
          <Alert tone="error">
            {t(isTooMany(register.error) ? 'errors.tooManyAttempts' : 'errors.saveFailed')}
          </Alert>
        )}
        <Button type="submit" withIcon fullWidth disabled={sending || !lists.data}>
          {sending ? t('register.sending') : t('register.submit')}
        </Button>
      </form>
    </Card>
  )
}
