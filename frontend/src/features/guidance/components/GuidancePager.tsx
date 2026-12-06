import { useTranslation } from 'react-i18next'
import { Button } from '../../../components/ui'
import styles from './GuidancePager.module.css'

type GuidancePagerProps = {
  /** Current page, starting at 0 (as the server counts) */
  page: number
  totalPages: number
  onChange: (page: number) => void
}

/** Previous / Next buttons under the list. Hidden when everything fits on one page. */
export function GuidancePager({ page, totalPages, onChange }: Readonly<GuidancePagerProps>) {
  const { t } = useTranslation('guidance')

  if (totalPages <= 1) {
    return null
  }

  return (
    <nav className={styles.pager} aria-label={t('pager.label')}>
      <Button variant="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>
        {t('pager.previous')}
      </Button>
      <p className={styles.status} aria-live="polite">
        {t('pager.status', { page: page + 1, total: totalPages })}
      </p>
      <Button
        variant="secondary"
        disabled={page >= totalPages - 1}
        onClick={() => onChange(page + 1)}
      >
        {t('pager.next')}
      </Button>
    </nav>
  )
}
