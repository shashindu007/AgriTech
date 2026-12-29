// Reads what happened to one offer and its order (ATC-075). Only administrators may read it (the
// server checks).
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type TradeHistory = components['schemas']['TradeHistoryResponse']

/** Which number the administrator has. The names are also the tables in the audit history. */
export const TRADE_KINDS = ['orders', 'offers'] as const
export type TradeKind = (typeof TRADE_KINDS)[number]

export const isTradeKind = (value: string | null | undefined): value is TradeKind =>
  TRADE_KINDS.some((kind) => kind === value)

/** The address of the page that shows this offer or order */
export const tradeAddress = (kind: TradeKind, id: number | string) =>
  `/admin/trades?kind=${kind}&id=${id}`

/** An offer with the order it became, and every recorded change, the oldest first */
export function useTradeHistory(kind: TradeKind, id: string) {
  return useQuery({
    queryKey: ['admin', 'trades', kind, id],
    queryFn: ({ signal }) => api.get<TradeHistory>(`/api/admin/${kind}/${id}/history`, signal),
  })
}
