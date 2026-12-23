import { useTranslation } from 'react-i18next'
import { formatReportDate } from '../../../lib/format'
import type { TimelineItem } from '../api/timelineQueries'
import { formatMonth, formatWeekday, monthOf, weeksOf } from './calendarDays'
import styles from './MonthGrid.module.css'
import { isLate } from './timelineText'

type MonthGridProps = {
  month: string
  items: readonly TimelineItem[]
  /** When the entries were loaded: what is late at that time */
  now: number
  today: string
  selected: string
  onSelect: (day: string) => void
}

/** One month like a phone calendar (ATC-024). Each day shows how many entries it has. */
export function MonthGrid({
  month,
  items,
  now,
  today,
  selected,
  onSelect,
}: Readonly<MonthGridProps>) {
  const { t } = useTranslation('timeline')
  const weeks = weeksOf(month)

  const dayButton = (day: string) => {
    const entries = items.filter((item) => item.date === day)
    const late = entries.filter((item) => isLate(item, now)).length
    const spoken = [
      formatReportDate(day),
      entries.length > 0 && t('grid.entries', { total: entries.length }),
      late > 0 && t('grid.late', { total: late }),
    ]
    const classes = [
      styles.day,
      monthOf(day) !== month && styles.otherMonth,
      day === today && styles.today,
      day === selected && styles.selected,
    ]
    return (
      <button
        type="button"
        className={classes.filter(Boolean).join(' ')}
        aria-label={spoken.filter(Boolean).join(', ')}
        aria-pressed={day === selected}
        aria-current={day === today ? 'date' : undefined}
        onClick={() => onSelect(day)}
      >
        <span>{Number(day.slice(8))}</span>
        {entries.length > 0 && (
          <span className={late > 0 ? `${styles.mark} ${styles.lateMark}` : styles.mark}>
            {late > 0 && '!'}
            {entries.length}
          </span>
        )}
      </button>
    )
  }

  return (
    <table className={styles.grid} aria-label={formatMonth(month)}>
      <thead>
        <tr>
          {weeks[0].map((day) => (
            <th key={day} scope="col">
              {formatWeekday(day)}
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {weeks.map((week) => (
          <tr key={week[0]}>
            {week.map((day) => (
              <td key={day}>{dayButton(day)}</td>
            ))}
          </tr>
        ))}
      </tbody>
    </table>
  )
}
