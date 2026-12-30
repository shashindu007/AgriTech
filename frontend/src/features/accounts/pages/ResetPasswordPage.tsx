import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link, useLocation, useNavigate } from 'react-router'
import { ApiError } from '../../../api/client'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { useChoosePassword } from '../api/passwordReset'
import formStyles from '../components/AccountForm.module.css'
import { PasswordField } from '../components/PasswordField'
import { invalidFields } from '../components/serverFields'
import { isTooMany } from '../components/tooMany'
import {
  newPasswordSchema,
  type NewPasswordValues,
  type PasswordResetErrorKey,
} from '../schemas/passwordResetSchema'
import styles from './AccountPages.module.css'

/** The code of the link: after "#token=", so the browser never sends it to any server */
function readToken(hash: string): string {
  return new URLSearchParams(hash.replace(/^#/, '')).get('token')?.trim() ?? ''
}

/** A used, old or unknown link: the server answers 400 BAD_REQUEST */
const linkNoLongerWorks = (error: unknown) =>
  error instanceof ApiError && error.status === 400 && error.code === 'BAD_REQUEST'

/**
 * Choosing a new password with the link from the email (ATC-003). The code is taken out of the
 * address at once, so it is not left in the history or seen over someone's shoulder.
 */
export function ResetPasswordPage() {
  const { t } = useTranslation('accounts')
  const { hash, pathname } = useLocation()
  const navigate = useNavigate()
  // Read once: the address no longer has it after the first render
  const [token] = useState(() => readToken(hash))
  const choose = useChoosePassword()
  // Also after the answer, while the sign-in page is downloaded: the link works only once
  const saving = choose.isPending || choose.isSuccess
  const {
    register: field,
    handleSubmit,
    formState: { errors },
  } = useForm<NewPasswordValues>({
    resolver: zodResolver(newPasswordSchema),
    defaultValues: { newPassword: '', repeatPassword: '' },
  })

  useEffect(() => {
    if (hash) void navigate(pathname, { replace: true })
  }, [hash, pathname, navigate])

  const onSubmit = handleSubmit(({ newPassword }) =>
    choose.mutate(
      { token, newPassword },
      { onSuccess: () => void navigate('/sign-in?reset=1', { replace: true }) },
    ),
  )

  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as PasswordResetErrorKey}`) : undefined
  const serverSaysInvalid = invalidFields(choose.error).includes('newPassword')

  if (!token || linkNoLongerWorks(choose.error)) {
    return (
      <div className={styles.page}>
        <PageHeader title={t('passwordReset.chooseTitle')} />
        <Alert tone="error" title={t('passwordReset.linkInvalidTitle')}>
          {t('passwordReset.linkInvalidText')}
        </Alert>
        <p className={styles.switch}>
          <Link to="/forgot-password">{t('passwordReset.askAgain')}</Link>
        </p>
      </div>
    )
  }

  return (
    <div className={styles.page}>
      <PageHeader
        title={t('passwordReset.chooseTitle')}
        subtitle={t('passwordReset.chooseIntro')}
      />
      <Card className={formStyles.card}>
        <form className={formStyles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
          <PasswordField
            label={t('passwordReset.newPassword')}
            hint={t('register.passwordHint')}
            autoComplete="new-password"
            error={
              errorText(errors.newPassword?.message) ??
              (serverSaysInvalid ? t('errors.serverInvalid') : undefined)
            }
            {...field('newPassword')}
          />
          <PasswordField
            label={t('passwordReset.repeatPassword')}
            autoComplete="new-password"
            error={errorText(errors.repeatPassword?.message)}
            {...field('repeatPassword')}
          />
          {choose.isError && !serverSaysInvalid && (
            <Alert tone="error">
              {t(isTooMany(choose.error) ? 'errors.tooManyAttempts' : 'errors.passwordNotChanged')}
            </Alert>
          )}
          <Button type="submit" withIcon fullWidth disabled={saving}>
            {saving ? t('passwordReset.saving') : t('passwordReset.save')}
          </Button>
        </form>
      </Card>
    </div>
  )
}
