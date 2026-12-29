// Changes to the signed-in farmer's price alerts (ATC-052).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { PriceAlertValues } from '../schemas/priceAlertSchema'
import { priceAlertKeys, type PriceAlert } from './alertQueries'

type NewAlert = components['schemas']['CreatePriceAlertRequest']
type NewTarget = components['schemas']['ChangePriceAlertRequest']

const ADDRESS = '/api/prices/alerts'

const toTarget = (values: PriceAlertValues): NewTarget => ({
  direction: values.direction,
  targetPriceLkr: Number(values.price),
})

const toNewAlert = (values: PriceAlertValues): NewAlert => ({
  cropId: Number(values.cropId),
  // Left empty for any market
  marketId: values.marketId ? Number(values.marketId) : null,
  priceType: values.priceType as NewAlert['priceType'],
  unitId: Number(values.unitId),
  ...toTarget(values),
})

/**
 * For every change to the alerts. Without internet it must fail with a message, not wait and be
 * sent later by itself. The list loads again also after an error: the alert may be reached or
 * removed in the meantime.
 */
function useChangeOptions() {
  const queryClient = useQueryClient()
  return {
    networkMode: 'always',
    onSettled: (_answer: unknown, error: unknown) => {
      const reloaded = queryClient.invalidateQueries({ queryKey: priceAlertKeys.all })
      // After an error the farmer sees the message at once, not after the reload
      return error ? undefined : reloaded
    },
  } as const
}

/** Saves a new alert, or another target for the one with this id. */
export function useSavePriceAlert(id?: number) {
  return useMutation({
    ...useChangeOptions(),
    mutationFn: (values: PriceAlertValues) =>
      id === undefined
        ? api.post<PriceAlert>(ADDRESS, toNewAlert(values))
        : api.put<PriceAlert>(`${ADDRESS}/${String(id)}`, toTarget(values)),
  })
}

export type PriceAlertAction = { id: number; action: 'reactivate' | 'remove' }

/** One tap on an alert: wait for the next report again, or remove it. */
export function usePriceAlertAction() {
  return useMutation({
    ...useChangeOptions(),
    mutationFn: async ({ id, action }: PriceAlertAction) => {
      const address = `${ADDRESS}/${String(id)}`
      if (action === 'remove') await api.delete(address)
      else await api.post<PriceAlert>(`${address}/reactivate`)
    },
  })
}
