import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, Input } from '../../../components/ui'
import { useSignIn } from '../api/session'
import { signInSchema, type SignInErrorKey, type SignInValues } from '../schemas/signInSchema'
import styles from './AccountForm.module.css'
import { PasswordField } from './PasswordField'

/** What went wrong, without saying whether the email address has an account. */
function problemKey(error: unknown) {
  const { status = 0, code } = error instanceof ApiError ? error : {}
  // The server says this only after the right password
  if (code === 'ACCOUNT_SUSPENDED') return 'errors.accountSuspended'
  if (status === 401) return 'errors.wrongDetails'
  if (status === 429) return 'errors.tooManyAttempts'
  return 'errors.signInFailed'
}

/** Email and password (ATC-002). The page decides where to go after signing in. */
export function SignInForm() {
  const { t } = useTranslation('accounts')
  const signIn = useSignIn()
  const {
    register: field,
    handleSubmit,
    formState: { errors },
  } = useForm<SignInValues>({
    resolver: zodResolver(signInSchema),
    defaultValues: { email: '', password: '' },
  })

  const onSubmit = handleSubmit(({ email, password }) =>
    signIn.mutate({ email: email.trim(), password }),
  )

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as SignInErrorKey}`) : undefined

  return (
    <Card className={styles.card}>
      <form className={styles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
        <Input
          type="email"
          label={t('signIn.email')}
          autoComplete="username"
          inputMode="email"
          error={errorText(errors.email?.message)}
          {...field('email')}
        />
        <PasswordField
          label={t('signIn.password')}
          autoComplete="current-password"
          error={errorText(errors.password?.message)}
          {...field('password')}
        />
        {signIn.isError && <Alert tone="error">{t(problemKey(signIn.error))}</Alert>}
        <Button type="submit" withIcon fullWidth disabled={signIn.isPending}>
          {signIn.isPending ? t('signIn.sending') : t('signIn.submit')}
        </Button>
      </form>
    </Card>
  )
}
