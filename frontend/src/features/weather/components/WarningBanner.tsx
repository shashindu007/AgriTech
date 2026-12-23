import { useTranslation } from 'react-i18next'
import { ApiError } from '../../../api/client'
import { Alert, Button } from '../../../components/ui'
import { useWarnings } from '../api/queries'
import { WarningDetails } from './WarningDetails'
import styles from './Warnings.module.css'

/**
 * The official warnings that cover a district now (ATC-035). When they cannot be loaded, this is
 * said clearly: it must never look like "no warnings". No warnings never means "safe".
 */
export function WarningBanner({ districtId }: Readonly<{ districtId: number }>) {
  const { t, i18n } = useTranslation('weather')
  const { data, error, isPending, refetch } = useWarnings(districtId)
  const noAccess = error instanceof ApiError && (error.status === 401 || error.status === 403)
  const sinhala = i18n.language === 'si'

  return (
    <section className={styles.banner} aria-label={t('warnings.title')}>
      {isPending && (
        <p role="status" className={styles.quiet}>
          {t('warnings.loading')}
        </p>
      )}
      {error && (
        <>
          <Alert tone="error" title={t('warnings.failedTitle')}>
            {t(data?.length ? 'warnings.failedOld' : 'warnings.failedText')}
          </Alert>
          {!noAccess && (
            <Button variant="secondary" onClick={() => void refetch()}>
              {t('state.retry')}
            </Button>
          )}
        </>
      )}
      {!error && data?.length === 0 && <p className={styles.quiet}>{t('warnings.none')}</p>}
      {data?.map((warning) => (
        <Alert
          key={warning.id}
          title={`${warning.severity ? t(`warnings.severity.${warning.severity}`) : ''}: ${
            (sinhala ? warning.titleSi : warning.titleEn) ?? ''
          }`}
        >
          {i18n.language === 'ta' && <p className={styles.line}>{t('warnings.noTamil')}</p>}
          <p className={styles.message} lang={sinhala ? 'si' : 'en'}>
            {sinhala ? warning.messageSi : warning.messageEn}
          </p>
          <WarningDetails warning={warning} />
        </Alert>
      ))}
    </section>
  )
}
