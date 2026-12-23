import { useTranslation } from 'react-i18next'
import { formatUpdatedAt } from '../../../lib/format'
import type { WeatherWarning } from '../api/queries'
import styles from './Warnings.module.css'

type WarningDetailsProps = {
  warning: Pick<WeatherWarning, 'issuedAt' | 'validUntil' | 'sourceUrl'>
}

/** Where a warning comes from and when it counts: always shown with it (ATC-035). */
export function WarningDetails({ warning }: Readonly<WarningDetailsProps>) {
  const { t } = useTranslation('weather')
  const { issuedAt, validUntil, sourceUrl } = warning
  return (
    <>
      <p className={styles.line}>
        {t('warnings.source')} {t('warnings.sourceName')}
      </p>
      {issuedAt && (
        <p className={styles.line}>
          {t('warnings.issued')} <time dateTime={issuedAt}>{formatUpdatedAt(issuedAt)}</time>
        </p>
      )}
      {validUntil && (
        <p className={styles.line}>
          {t('warnings.until')} <time dateTime={validUntil}>{formatUpdatedAt(validUntil)}</time>
        </p>
      )}
      {sourceUrl && (
        <a href={sourceUrl} target="_blank" rel="noreferrer" className={styles.link}>
          {t('warnings.link')}
        </a>
      )}
    </>
  )
}
