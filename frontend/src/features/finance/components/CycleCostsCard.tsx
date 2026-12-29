import { useTranslation } from 'react-i18next'
import { Badge, Card, CardSubheading } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CycleCosts } from '../api/queries'
import styles from './CycleCostsCard.module.css'
import { CycleHarvest } from './CycleHarvest'
import { CycleResult } from './CycleResult'

type CycleCostsCardProps = { cycle: CycleCosts }

const STATUS_TONE = { ACTIVE: 'green', COMPLETED: 'neutral', ABANDONED: 'alert' } as const

/** A share of the total as a whole number, so the bars and the text agree (0 < share < 1 shows 1) */
function percentOf(amount: number, total: number): number {
  if (total <= 0) return 0
  const percent = Math.round((amount / total) * 100)
  return percent === 0 && amount > 0 ? 1 : percent
}

/**
 * What one crop cost (ATC-026): the total, and each kind of cost with its share, the largest first.
 * Below them are the income saved for the crop (ATC-027) and the estimated result (ATC-028),
 * and the expected harvest next to the actual one (ATC-029).
 * The bars only repeat the numbers next to them, so screen readers skip them.
 */
export function CycleCostsCard({ cycle }: Readonly<CycleCostsCardProps>) {
  const { t, i18n } = useTranslation('finance')
  const total = cycle.totalLkr ?? 0
  const status = cycle.status ?? 'ACTIVE'
  const title = nameIn(cycle.crop, i18n.language)
  const listId = `costs-${String(cycle.cropCycleId)}`

  return (
    <Card title={title} className={styles.card}>
      <div className={styles.facts}>
        <Badge tone={STATUS_TONE[status]}>{t(`status.${status}`)}</Badge>
        <span>
          {t(cycle.plotRemoved ? 'cycle.plotRemoved' : 'cycle.plot', { plot: cycle.plotName })}
        </span>
        {cycle.plantingDate && (
          <span>{t('cycle.planted', { date: formatReportDate(cycle.plantingDate) })}</span>
        )}
      </div>
      <p className={styles.total}>
        <span className={styles.totalLabel}>{t('cycle.total')}</span>
        <span className={styles.amount}>{formatRupees(total)}</span>
      </p>
      {(cycle.expenseCount ?? 0) === 0 ? (
        <p className={styles.soft}>{t('cycle.noCosts')}</p>
      ) : (
        <>
          <p className={styles.soft}>
            {t('cycle.count', { count: cycle.expenseCount })}
            {cycle.firstExpenseDate && cycle.lastExpenseDate && (
              <>
                {' · '}
                {cycle.firstExpenseDate === cycle.lastExpenseDate
                  ? formatReportDate(cycle.firstExpenseDate)
                  : t('cycle.between', {
                      first: formatReportDate(cycle.firstExpenseDate),
                      last: formatReportDate(cycle.lastExpenseDate),
                    })}
              </>
            )}
          </p>
          <CardSubheading id={listId} className={styles.heading}>
            {t('cycle.byKind')}
          </CardSubheading>
          <ul className={styles.kinds} aria-labelledby={listId}>
            {(cycle.categories ?? []).map(({ category = 'OTHER', amountLkr = 0 }) => {
              const percent = percentOf(amountLkr, total)
              return (
                <li key={category} className={styles.kind}>
                  <span className={styles.kindName}>{t(`category.${category}`)}</span>
                  <span className={styles.kindAmount}>
                    {formatRupees(amountLkr)}
                    <span className={styles.soft}> · {t('cycle.share', { percent })}</span>
                  </span>
                  <span className={styles.track} aria-hidden="true">
                    <span className={styles.fill} style={{ width: `${String(percent)}%` }} />
                  </span>
                </li>
              )
            })}
          </ul>
        </>
      )}
      <p className={styles.income}>
        {(cycle.incomeCount ?? 0) === 0
          ? t('cycle.noIncome')
          : t('cycle.income', { amount: formatRupees(cycle.incomeTotalLkr ?? 0) })}
      </p>
      <CycleResult cycle={cycle} />
      <CycleHarvest cycle={cycle} />
    </Card>
  )
}
