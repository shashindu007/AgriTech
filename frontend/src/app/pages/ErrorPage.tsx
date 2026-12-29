import { useTranslation } from 'react-i18next'
import { Link, useRouteError } from 'react-router'
import { Button, EmptyState, PageHeader } from '../../components/ui'
import { PageLoadError } from '../../lib/lazyPage'
import styles from './ErrorPage.module.css'

/**
 * Shown when a page crashes, instead of a blank screen. React Router catches the error and
 * shows this page; React then passes the error to Sentry (app/sentry.ts, onCaughtError),
 * so nothing is sent from here. The text never shows the error itself, only what to do.
 */
export function ErrorPage() {
  const { t } = useTranslation()
  // Nothing is broken: the page is only not here yet (ATC-104)
  const notDownloaded = useRouteError() instanceof PageLoadError

  return (
    <>
      <PageHeader title={t(notDownloaded ? 'error.notDownloadedTitle' : 'error.title')} />
      <EmptyState
        title={t(notDownloaded ? 'error.notDownloadedText' : 'error.text')}
        action={
          <div className={styles.actions}>
            <Button withIcon onClick={() => globalThis.location.reload()}>
              {t('error.reload')}
            </Button>
            <Link to="/">{t('error.home')}</Link>
          </div>
        }
      />
    </>
  )
}
