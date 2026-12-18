import { Button } from './Button'
import styles from './Pager.module.css'

type PagerProps = {
  /** Current page, starting at 0 (as the server counts) */
  page: number
  totalPages: number
  onChange: (page: number) => void
  /** Texts from the caller (i18n keys), for example "Page 2 of 5" as status */
  labels: { nav: string; previous: string; next: string; status: string }
}

/**
 * Previous / Next buttons under a list, with "Page 2 of 5" between them. Hidden when
 * everything fits on one page. The text comes from the caller, never from this component.
 */
export function Pager({ page, totalPages, onChange, labels }: Readonly<PagerProps>) {
  if (totalPages <= 1) {
    return null
  }

  return (
    <nav className={styles.pager} aria-label={labels.nav}>
      <Button variant="secondary" disabled={page === 0} onClick={() => onChange(page - 1)}>
        {labels.previous}
      </Button>
      <p className={styles.status} aria-live="polite">
        {labels.status}
      </p>
      <Button
        variant="secondary"
        disabled={page >= totalPages - 1}
        onClick={() => onChange(page + 1)}
      >
        {labels.next}
      </Button>
    </nav>
  )
}
