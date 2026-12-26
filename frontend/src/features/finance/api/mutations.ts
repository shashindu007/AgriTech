import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { IncomeValues } from '../schemas/incomeSchema'
import { financeKeys, type Income } from './queries'

type NewIncome = components['schemas']['RecordIncomeRequest']

/** Saves money received. The crop totals change too, so both lists are loaded again. */
export function useRecordIncome() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: IncomeValues) =>
      api.post<Income>('/api/finance/income', {
        source: values.source,
        incomeDate: values.incomeDate,
        amountLkr: Number(values.amountLkr),
        cropCycleId: values.cropCycleId ? Number(values.cropCycleId) : null,
        description: values.description || null,
      } satisfies NewIncome),
    onSettled: () => queryClient.invalidateQueries({ queryKey: financeKeys.all }),
  })
}
