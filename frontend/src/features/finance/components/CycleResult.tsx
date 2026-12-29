import { useTranslation } from 'react-i18next'
import { Badge, CardSubheading } from '../../../components/ui'
import { formatRupees } from '../../../lib/format'
import type { CycleCosts } from '../api/queries'
import styles from './CycleResult.module.css'

type CycleResultProps = { cycle: CycleCosts }

/** Which text compares the income with the costs, so a loss never depends on a colour or a minus sign */
function outcomeOf(result: number): 'more' | 'less' | 'same' {
  if (result === 0) return 'same'
  return result > 0 ? 'more' : 'less'
}

/** Which records the farmer still has to save before there is a result */
function missingOf(cycle: CycleCosts): 'both' | 'costs' | 'income' {
  const noCosts = (cycle.expenseCount ?? 0) === 0
  const noIncome = (cycle.incomeCount ?? 0) === 0
  if (noCosts && noIncome) return 'both'
  return noCosts ? 'costs' : 'income'
}

/**
 * Saved income minus saved costs of one crop (ATC-028), always labelled as an estimate.
 * The server sends no result while costs or income are missing; then this says what is missing
 * instead of showing a number that looks like a real profit or loss.
 */
export function CycleResult({ cycle }: Readonly<CycleResultProps>) {
  const { t } = useTranslation('finance')
  const result = cycle.resultLkr

  return (
    <div className={styles.result}>
      <div className={styles.head}>
        <CardSubheading className={styles.heading}>{t('result.title')}</CardSubheading>
        <Badge>{t('result.estimate')}</Badge>
      </div>
      {result == null ? (
        <p className={styles.note}>{t(`result.missing.${missingOf(cycle)}`)}</p>
      ) : (
        <>
          <p className={styles.amount}>
            {t(`result.${outcomeOf(result)}`, { amount: formatRupees(Math.abs(result)) })}
          </p>
          <p className={styles.note}>{t('result.note')}</p>
        </>
      )}
    </div>
  )
}
