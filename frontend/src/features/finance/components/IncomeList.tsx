import { useTranslation } from 'react-i18next'
import { Badge, Card, Tile } from '../../../components/ui'
import { formatReportDate, formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { Income } from '../api/queries'
import styles from './IncomeList.module.css'

/**
 * Saved income, the latest first, with the total of everything in the list (ATC-027). A sale that
 * the app added has a label, so the farmer does not enter it again (ATC-072).
 */
export function IncomeList({ income }: Readonly<{ income: readonly Income[] }>) {
  const { t, i18n } = useTranslation('finance')
  const total = income.reduce((sum, { amountLkr = 0 }) => sum + amountLkr, 0)

  return (
    <Card title={t('income.listTitle')}>
      <p className={styles.total}>
        <span>{t('income.total')}</span>
        <span className={styles.totalAmount}>{formatRupees(total)}</span>
      </p>
      <ul className={styles.list} aria-label={t('income.listTitle')}>
        {income.map((item) => (
          <li key={item.id}>
            <Tile className={styles.row}>
              <span className={styles.name}>{t(`income.${item.source ?? 'OTHER'}`)}</span>
              <span className={styles.amount}>{formatRupees(item.amountLkr ?? 0)}</span>
              <span className={styles.more}>
                {formatReportDate(item.incomeDate ?? '')}
                {item.crop && (
                  <>
                    {' · '}
                    {t('income.cropOnPlot', {
                      crop: nameIn(item.crop, i18n.language),
                      plot: item.plotName,
                    })}
                  </>
                )}
              </span>
              {item.orderId != null && (
                <span className={styles.label}>
                  <Badge>{t('income.soldInApp')}</Badge>
                </span>
              )}
              {item.description && <span className={styles.more}>{item.description}</span>}
            </Tile>
          </li>
        ))}
      </ul>
    </Card>
  )
}
