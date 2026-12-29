import { Card } from '../../../components/ui'
import type { TimelineItem } from '../api/timelineQueries'
import { TimelineEntry } from './TimelineEntry'
import styles from './TimelineList.module.css'
import { isLate, keyOf } from './timelineText'

type TimelineListProps = {
  title: string
  items: readonly TimelineItem[]
  /** When the entries were loaded: what is late at that time */
  now: number
  /** Shown when there are no entries; without it the card is left out */
  empty?: string
}

/** A card with entries of the farm calendar, in date order (ATC-024). */
export function TimelineList({ title, items, now, empty }: Readonly<TimelineListProps>) {
  if (items.length === 0 && !empty) return null
  return (
    <Card title={title} headingLevel={3}>
      {items.length === 0 ? (
        <p className={styles.empty}>{empty}</p>
      ) : (
        <ul className={styles.list}>
          {items.map((item) => (
            <TimelineEntry key={keyOf(item)} item={item} late={isLate(item, now)} />
          ))}
        </ul>
      )}
    </Card>
  )
}
