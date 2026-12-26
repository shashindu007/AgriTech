import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Input, Select } from '../../../components/ui'
import { formatReportDate, todayInSriLanka } from '../../../lib/format'
import { nameIn } from '../../../lib/names'
import type { CycleCosts } from '../api/queries'
import {
  INCOME_SOURCES,
  incomeSchema,
  type IncomeErrorKey,
  type IncomeInput,
  type IncomeValues,
} from '../schemas/incomeSchema'
import styles from './IncomeForm.module.css'

type IncomeFormProps = {
  /** The farmer's crops, also finished ones; empty while loading or when loading failed */
  cycles: readonly CycleCosts[]
  cropsFailed: boolean
  onSave: (values: IncomeValues) => void
  onClose: () => void
  pending: boolean
}

/** Money received on a day, with the crop it came from when that is known (ATC-027). */
export function IncomeForm({
  cycles,
  cropsFailed,
  onSave,
  onClose,
  pending,
}: Readonly<IncomeFormProps>) {
  const { t, i18n } = useTranslation('finance')
  const today = todayInSriLanka()
  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<IncomeInput, unknown, IncomeValues>({
    resolver: zodResolver(incomeSchema),
    defaultValues: {
      source: '',
      incomeDate: today,
      amountLkr: '',
      cropCycleId: '',
      description: '',
    },
  })
  // A sale completed in the app adds its own income, so the same money could be entered twice
  const sale = useWatch({ control, name: 'source' }) === 'SALE'

  const field = (name: keyof IncomeInput) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`income.errors.${message as IncomeErrorKey}`) : undefined,
      ...register(name),
    }
  }

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Select
          label={t('income.source')}
          hint={sale ? t('income.saleHint') : undefined}
          {...field('source')}
        >
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {INCOME_SOURCES.map((source) => (
            <option key={source} value={source}>
              {t(`income.${source}`)}
            </option>
          ))}
        </Select>
        <Input type="date" max={today} label={t('income.date')} {...field('incomeDate')} />
        <Input inputMode="decimal" label={t('income.amount')} {...field('amountLkr')} />
        <Select
          label={t('income.crop')}
          hint={t(cropsFailed ? 'income.cropsFailed' : 'income.cropHint')}
          {...field('cropCycleId')}
        >
          <option value="">{t('income.noCrop')}</option>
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
        <Input
          label={t('income.description')}
          hint={t('income.descriptionHint')}
          {...field('description')}
        />
      </div>
      <div className={styles.buttons}>
        <Button type="submit" disabled={pending}>
          {t(pending ? 'income.saving' : 'income.save')}
        </Button>
        <Button variant="secondary" onClick={onClose} disabled={pending}>
          {t('income.close')}
        </Button>
      </div>
    </form>
  )
}
