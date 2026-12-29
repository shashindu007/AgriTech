import { useTranslation } from 'react-i18next'
import { Card, Chip, Input, Select } from '../../../components/ui'
import { formatReportDate } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CycleCosts } from '../api/queries'
import styles from './MoneySummary.module.css'
import {
  QUICK_PERIODS,
  quickPeriod,
  type Period,
  type PeriodProblem,
  type QuickPeriod,
} from './summaryPeriod'

type SummaryPickerProps = {
  period: Period
  problem: PeriodProblem | undefined
  cropId: number | undefined
  /** The farmer's crops, also finished ones; empty while loading or when loading failed */
  cycles: readonly CycleCosts[]
  cropsFailed: boolean
  today: string
  onPeriod: (period: Period) => void
  onCrop: (cropId: string) => void
}

/** The days and the crop of the summary (ATC-030): a quick choice, or the farmer's own dates. */
export function SummaryPicker({
  period,
  problem,
  cropId,
  cycles,
  cropsFailed,
  today,
  onPeriod,
  onCrop,
}: Readonly<SummaryPickerProps>) {
  const { t, i18n } = useTranslation('finance')

  const isChosen = (kind: QuickPeriod) => {
    const quick = quickPeriod(kind, today)
    return quick.from === period.from && quick.to === period.to
  }

  const dateField = (field: keyof Period) => (
    <Input
      type="date"
      label={t(`summary.${field}`)}
      value={period[field]}
      onChange={(event) => onPeriod({ ...period, [field]: event.target.value })}
      error={problem?.field === field ? t(`summary.errors.${problem.key}`) : undefined}
    />
  )

  return (
    <Card title={t('summary.choose')} className="no-print">
      <div role="group" aria-label={t('summary.quick')} className={styles.chips}>
        {QUICK_PERIODS.map((kind) => (
          <Chip
            key={kind}
            selected={isChosen(kind)}
            onClick={() => onPeriod(quickPeriod(kind, today))}
          >
            {t(`summary.period.${kind}`)}
          </Chip>
        ))}
      </div>
      <div className={styles.fields}>
        {dateField('from')}
        {dateField('to')}
        <Select
          label={t('summary.crop')}
          value={cropId ?? ''}
          onChange={(event) => onCrop(event.target.value)}
          error={cropsFailed ? t('summary.cropsFailed') : undefined}
        >
          <option value="">{t('summary.allCrops')}</option>
          {cycles.map((cycle) => (
            <option key={cycle.cropCycleId} value={cycle.cropCycleId}>
              {t('income.cropOption', {
                crop: nameIn(cycle.crop, i18n.language),
                plot: cycle.plotName,
                date: formatReportDate(cycle.plantingDate ?? today),
              })}
            </option>
          ))}
        </Select>
      </div>
    </Card>
  )
}
