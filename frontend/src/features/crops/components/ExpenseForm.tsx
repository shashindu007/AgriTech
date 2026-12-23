import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useTranslation } from 'react-i18next'
import { Button, Input, Select } from '../../../components/ui'
import { todayInSriLanka } from '../../../lib/format'
import type { CropErrorKey } from '../schemas/amounts'
import {
  EXPENSE_CATEGORIES,
  expenseSchema,
  type ExpenseInput,
  type ExpenseValues,
} from '../schemas/expenseSchemas'
import styles from './CropRecordForms.module.css'

type ExpenseFormProps = {
  onSave: (values: ExpenseValues) => void
  onClose: () => void
  pending: boolean
}

/** Money spent on a crop on a day, with optional details (ATC-020). */
export function ExpenseForm({ onSave, onClose, pending }: Readonly<ExpenseFormProps>) {
  const { t } = useTranslation('crops')
  const today = todayInSriLanka()
  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<ExpenseInput, unknown, ExpenseValues>({
    resolver: zodResolver(expenseSchema),
    defaultValues: { category: '', expenseDate: today, amountLkr: '', description: '' },
  })
  // A fertilizer record saves its own cost, so the same cost could be entered twice
  const fertilizer = useWatch({ control, name: 'category' }) === 'FERTILIZER'

  const field = (name: keyof ExpenseInput) => {
    const message = errors[name]?.message
    return {
      error: message ? t(`errors.${message as CropErrorKey}`) : undefined,
      ...register(name),
    }
  }

  return (
    <form className={styles.form} onSubmit={(event) => void handleSubmit(onSave)(event)} noValidate>
      <div className={styles.fields}>
        <Select
          label={t('expense.category')}
          hint={fertilizer ? t('expense.fertilizerHint') : undefined}
          {...field('category')}
        >
          <option value="">{t('select.choose', { ns: 'common' })}</option>
          {EXPENSE_CATEGORIES.map((category) => (
            <option key={category} value={category}>
              {t(`expense.${category}`)}
            </option>
          ))}
        </Select>
        <Input type="date" max={today} label={t('expense.date')} {...field('expenseDate')} />
        <Input inputMode="decimal" label={t('expense.amount')} {...field('amountLkr')} />
        <Input
          label={t('expense.description')}
          hint={t('expense.descriptionHint')}
          {...field('description')}
        />
      </div>
      <div className={styles.buttons}>
        <Button type="submit" disabled={pending}>
          {pending ? t('cycle.saving') : t('expense.save')}
        </Button>
        <Button variant="secondary" onClick={onClose} disabled={pending}>
          {t('stage.close')}
        </Button>
      </div>
    </form>
  )
}
