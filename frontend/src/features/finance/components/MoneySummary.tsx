import { useTranslation } from 'react-i18next'
import { Badge, Card, Table, Tile } from '../../../components/ui'
import { formatFullDate, formatRupees } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CropMoney, MoneySummary as Summary } from '../api/queries'
import styles from './MoneySummary.module.css'

/** Which text compares the income with the costs, so a loss never depends on a minus sign */
function outcomeOf(result: number): 'more' | 'less' | 'same' {
  if (result === 0) return 'same'
  return result > 0 ? 'more' : 'less'
}

/** The costs, the income and the estimated result of the chosen days (ATC-030), also on paper. */
export function MoneySummary({ summary }: Readonly<{ summary: Summary }>) {
  const { t, i18n } = useTranslation('finance')
  const { costs = [], income = [], crops = [], resultLkr } = summary

  const resultText = (result: number | null | undefined) =>
    result == null
      ? t('summary.notKnown')
      : t(`summary.${outcomeOf(result)}`, { amount: formatRupees(Math.abs(result)) })

  const cropCell = (row: CropMoney) => {
    if (row.cropCycleId == null) return t('summary.withoutCrop')
    return (
      <span className={styles.crop}>
        <strong>{nameIn(row.crop, i18n.language)}</strong>
        <span className={styles.soft}>
          {t(row.plotRemoved ? 'cycle.plotRemoved' : 'cycle.plot', { plot: row.plotName })}
          {row.plantingDate && (
            <>
              {' · '}
              {t('cycle.planted', { date: formatFullDate(row.plantingDate) })}
            </>
          )}
        </span>
      </span>
    )
  }

  const total = (label: string, amount: number | undefined, note: string) => (
    <Tile className={styles.total}>
      <span>{label}</span>
      <span className={styles.amount}>{formatRupees(amount ?? 0)}</span>
      <span className={styles.soft}>{note}</span>
    </Tile>
  )

  const amounts = (title: string, rows: readonly (readonly [name: string, amount: number])[]) =>
    rows.length > 0 && (
      <Card title={title}>
        <ul className={styles.amounts} aria-label={title}>
          {rows.map(([name, amount]) => (
            <li key={name} className={styles.row}>
              <span>{name}</span>
              <span className={styles.number}>{formatRupees(amount)}</span>
            </li>
          ))}
        </ul>
      </Card>
    )

  return (
    <>
      <Card
        title={t('summary.between', {
          from: formatFullDate(summary.from ?? ''),
          to: formatFullDate(summary.to ?? ''),
        })}
      >
        <div className={styles.totals}>
          {total(
            t('summary.costs'),
            summary.costTotalLkr,
            t('summary.costCount', { count: summary.costCount ?? 0 }),
          )}
          {total(
            t('summary.income'),
            summary.incomeTotalLkr,
            t('summary.incomeCount', { count: summary.incomeCount ?? 0 }),
          )}
        </div>
        <Tile className={styles.total}>
          <span className={styles.resultHead}>
            {t('result.title')}
            <Badge>{t('result.estimate')}</Badge>
          </span>
          <span className={styles.amount}>
            {resultLkr == null
              ? t('summary.notKnown')
              : t(`result.${outcomeOf(resultLkr)}`, { amount: formatRupees(Math.abs(resultLkr)) })}
          </span>
          <span className={styles.soft}>
            {t(resultLkr == null ? 'summary.missing' : 'summary.note')}
          </span>
        </Tile>
      </Card>

      <div className={styles.lists}>
        {amounts(
          t('summary.costsByKind'),
          costs.map(({ category = 'OTHER', amountLkr = 0 }) => [
            t(`category.${category}`),
            amountLkr,
          ]),
        )}
        {amounts(
          t('summary.incomeByKind'),
          income.map(({ source = 'OTHER', amountLkr = 0 }) => [t(`income.${source}`), amountLkr]),
        )}
      </div>

      <Card title={t('summary.byCrop')}>
        <Table
          caption={t('summary.byCrop')}
          columns={[
            { header: t('summary.cropColumn'), cell: cropCell },
            {
              header: t('summary.costs'),
              align: 'end',
              cell: (row) => (
                <span className={styles.number}>{formatRupees(row.costLkr ?? 0)}</span>
              ),
            },
            {
              header: t('summary.income'),
              align: 'end',
              cell: (row) => (
                <span className={styles.number}>{formatRupees(row.incomeLkr ?? 0)}</span>
              ),
            },
            { header: t('result.title'), align: 'end', cell: (row) => resultText(row.resultLkr) },
          ]}
          rows={crops}
          rowKey={(row) => row.cropCycleId ?? 'none'}
        />
      </Card>
    </>
  )
}
