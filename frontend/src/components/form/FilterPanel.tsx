import { useId, useState, type ReactNode } from 'react'
import { Button } from '../ui'
import styles from './FilterPanel.module.css'

type FilterPanelProps = {
  /** Texts from the caller (i18n keys). The button also says how many filters are in use. */
  labels: { button: string; group: string; clear: string }
  /** Whether a filter is in use, so there is something to clear */
  inUse: boolean
  onClear: () => void
  /** The fields */
  children: ReactNode
}

/**
 * The filters of a search page (ATC-058, ATC-080). On a phone the fields open with a button, so the
 * results stay near the top.
 */
export function FilterPanel({ labels, inUse, onClear, children }: Readonly<FilterPanelProps>) {
  const fieldsId = useId()
  const [open, setOpen] = useState(false)
  // A new key empties the typed fields too, also a value with a mistake that was never used
  const [cleared, setCleared] = useState(0)

  return (
    <div className={styles.panel}>
      <Button
        variant="secondary"
        className={styles.toggle}
        aria-expanded={open}
        aria-controls={fieldsId}
        onClick={() => setOpen(!open)}
      >
        {labels.button}
      </Button>
      <div
        id={fieldsId}
        role="group"
        aria-label={labels.group}
        className={open ? styles.body : `${styles.body} ${styles.closed}`}
      >
        <div key={cleared} className={styles.fields}>
          {children}
        </div>
        {inUse && (
          <Button
            variant="secondary"
            className={styles.clear}
            onClick={() => {
              setCleared(cleared + 1)
              onClear()
            }}
          >
            {labels.clear}
          </Button>
        )}
      </div>
    </div>
  )
}
