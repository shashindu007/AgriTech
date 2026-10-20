import styles from './ProgressBar.module.css'

type ProgressBarProps = {
  value: number
  max: number
  /** What the bar measures, read by screen readers, for example "Days to harvest" */
  label: string
  /** primary = green (growing), harvest = yellow (ready to harvest) */
  tone?: 'primary' | 'harvest'
}

/** Thin pill-shaped bar, for example days since planting out of days to harvest. */
export function ProgressBar({ value, max, label, tone = 'primary' }: ProgressBarProps) {
  const safeMax = max > 0 ? max : 1
  const clamped = Math.min(Math.max(value, 0), safeMax)
  const percent = (clamped / safeMax) * 100

  return (
    <div
      className={styles.track}
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={safeMax}
      aria-valuenow={clamped}
      data-tone={tone}
    >
      <div className={`${styles.fill} ${styles[tone]}`} style={{ width: `${percent}%` }} />
    </div>
  )
}
