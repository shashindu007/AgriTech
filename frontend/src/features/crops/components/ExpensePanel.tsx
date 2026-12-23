import { useTranslation } from 'react-i18next'
import { formatRupees } from '../../../lib/format'
import { useRecordExpense } from '../api/mutations'
import { useExpenses, type CropCycle } from '../api/queries'
import { ExpenseForm } from './ExpenseForm'
import { RecordPanel } from './RecordPanel'

type ExpensePanelProps = { cycle: CropCycle; onClose: () => void }

/** The costs of a crop, also the ones saved with fertilizer, and a form to add more (ATC-020). */
export function ExpensePanel({ cycle, onClose }: Readonly<ExpensePanelProps>) {
  const { t } = useTranslation('crops')
  const id = cycle.id ?? 0
  const expenses = useExpenses(id)
  const save = useRecordExpense(id)

  const rows = expenses.data?.map((expense) => ({
    id: expense.id ?? 0,
    title: t(`expense.${expense.category ?? 'OTHER'}`),
    date: expense.expenseDate ?? '',
    lines: [formatRupees(expense.amountLkr ?? 0), expense.productName, expense.description].filter(
      (line) => typeof line === 'string',
    ),
  }))

  return (
    <RecordPanel
      texts="expense"
      rows={rows}
      loadFailed={expenses.isError}
      save={save}
      active={cycle.status === 'ACTIVE'}
      onClose={onClose}
    >
      <ExpenseForm
        // The key empties the form after each save
        key={save.data?.id ?? 'first'}
        onSave={(values) => save.mutate(values)}
        onClose={onClose}
        pending={save.isPending}
      />
    </RecordPanel>
  )
}
