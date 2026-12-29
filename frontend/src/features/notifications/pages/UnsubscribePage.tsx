import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useLocation } from 'react-router'
import { ApiError } from '../../../api/client'
import { FocusBox } from '../../../components/layout/FocusBox'
import { Alert, Button, Card, PageHeader } from '../../../components/ui'
import { useStopEmails } from '../api/preferences'
import styles from './UnsubscribePage.module.css'

/** The code of the link: after "#code=", so the browser never sends it with the page */
const readCode = (hash: string) =>
  new URLSearchParams(hash.replace(/^#/, '')).get('code')?.trim() ?? ''

/** The server does not know the code, or it is too long to be one */
const linkDoesNotWork = (error: unknown) =>
  error instanceof ApiError && (error.status === 404 || error.status === 400)

/**
 * Stops all emails about news with the link in any of them, without signing in (ATC-087). Opening
 * the page changes nothing: some mail programs open every link to check it.
 */
export function UnsubscribePage() {
  const { t } = useTranslation('notifications')
  const { hash } = useLocation()
  const code = readCode(hash)
  const stop = useStopEmails()

  const content = (): ReactNode => {
    if (stop.isSuccess) {
      return (
        <Alert tone="success" title={t('unsubscribe.doneTitle')}>
          {t('unsubscribe.doneText')}
        </Alert>
      )
    }
    if (!code || linkDoesNotWork(stop.error)) {
      return (
        <Alert tone="error" title={t('unsubscribe.invalidTitle')}>
          {t('unsubscribe.invalidText')}
        </Alert>
      )
    }
    return (
      <Card className={styles.card}>
        <p>{t('unsubscribe.text')}</p>
        <p className={styles.muted}>{t('unsubscribe.stillText')}</p>
        {stop.isError && <Alert tone="error">{t('unsubscribe.failed')}</Alert>}
        <Button fullWidth disabled={stop.isPending} onClick={() => stop.mutate(code)}>
          {stop.isPending ? t('unsubscribe.stopping') : t('unsubscribe.stop')}
        </Button>
      </Card>
    )
  }

  return (
    <div className={styles.page}>
      <PageHeader title={t('unsubscribe.title')} />
      <FocusBox shown={stop.isSuccess}>{content()}</FocusBox>
      <Link to="/notifications/settings" className={styles.link}>
        {t('unsubscribe.settings')}
      </Link>
    </div>
  )
}
