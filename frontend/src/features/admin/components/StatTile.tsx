import type { ReactNode } from 'react'
import { Tile } from '../../../components/ui'
import styles from './Statistics.module.css'

type StatTileProps = {
  label: string
  /** Already formatted, for example "1,284" or "Rs 6,160" */
  value: string
  /** What the number counts, in a few words */
  note?: ReactNode
}

/** One total with its name (ATC-096). Use it inside a dl. */
export function StatTile({ label, value, note }: Readonly<StatTileProps>) {
  return (
    <Tile className={styles.stat}>
      <dt>{label}</dt>
      <dd className={styles.value}>{value}</dd>
      {note && <dd className={styles.quiet}>{note}</dd>}
    </Tile>
  )
}
