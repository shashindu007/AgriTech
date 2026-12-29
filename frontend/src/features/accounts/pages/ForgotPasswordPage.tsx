import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { Alert, Button, Card, Input, PageHeader } from '../../../components/ui'
import { useRequestResetLink } from '../api/passwordReset'
import formStyles from '../components/AccountForm.module.css'
import { invalidFields } from '../components/serverFields'
import { isTooMany } from '../components/tooMany'
import {
  resetLinkSchema,
  type PasswordResetErrorKey,
  type ResetLinkValues,
} from '../schemas/passwordResetSchema'
import styles from './AccountPages.module.css'

/**
 * Asks for a link to choose a new password (ATC-003). The answer is the same whether the email has
 * an account or not, so this page never tells who has one.
 */
export function ForgotPasswordPage() {
  const { t } = useTranslation('accounts')
  const requestLink = useRequestResetLink()
  const {
    register: field,
    handleSubmit,
    formState: { errors },
  } = useForm<ResetLinkValues>({
    resolver: zodResolver(resetLinkSchema),
    defaultValues: { email: '' },
  })

  const onSubmit = handleSubmit(({ email }) => requestLink.mutate({ email: email.trim() }))
  const serverSaysInvalid = invalidFields(requestLink.error).includes('email')
  const errorText = (message: string | undefined) =>
    message ? t(`errors.${message as PasswordResetErrorKey}`) : undefined

  return (
    <div className={styles.page}>
      <PageHeader title={t('passwordReset.askTitle')} subtitle={t('passwordReset.askIntro')} />
      {requestLink.isSuccess ? (
        <Alert tone="success" title={t('passwordReset.sentTitle')}>
          {t('passwordReset.sentText')}
        </Alert>
      ) : (
        <Card className={formStyles.card}>
          <form className={formStyles.form} onSubmit={(event) => void onSubmit(event)} noValidate>
            <Input
              type="email"
              label={t('signIn.email')}
              autoComplete="username"
              inputMode="email"
              error={
                errorText(errors.email?.message) ??
                (serverSaysInvalid ? t('errors.emailFormat') : undefined)
              }
              {...field('email')}
            />
            {requestLink.isError && !serverSaysInvalid && (
              <Alert tone="error">
                {t(
                  isTooMany(requestLink.error) ? 'errors.tooManyAttempts' : 'errors.requestFailed',
                )}
              </Alert>
            )}
            <Button type="submit" withIcon fullWidth disabled={requestLink.isPending}>
              {requestLink.isPending ? t('passwordReset.sending') : t('passwordReset.send')}
            </Button>
          </form>
        </Card>
      )}
      <p className={styles.switch}>
        <Link to="/sign-in">{t('passwordReset.backToSignIn')}</Link>
      </p>
    </div>
  )
}
