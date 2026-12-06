// Changes to reference prices by an administrator (ATC-051): upload a price file or add one
// price. Types come from the backend's OpenAPI description, never written by hand.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { referencePriceKeys, type MarketPrice } from './queries'

export type PriceImportResult = components['schemas']['PriceImportResponse']
export type PriceRowError = components['schemas']['RowError']
export type RowProblem = NonNullable<PriceRowError['problem']>
export type NewPrice = components['schemas']['CreatePriceRequest']

export type PriceUpload = {
  file: File
  sourceCode: string
  /** Calendar day like "2026-11-25" */
  reportDate: string
}

/** The address of an upload: the source and date go in the query, the file in the body. */
export function uploadPath({ sourceCode, reportDate }: Omit<PriceUpload, 'file'>): string {
  const params = new URLSearchParams({ sourceCode, reportDate })
  return `/api/admin/prices/imports?${params.toString()}`
}

/** New prices change the public list and its filters, so both are asked again. */
function useRefreshPriceLists() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: referencePriceKeys.all }),
      queryClient.invalidateQueries({ queryKey: referencePriceKeys.filterOptions }),
    ])
}

/** Uploads a CSV price file. Good rows are saved; the result lists every other row. */
export function useUploadPriceFile() {
  const refresh = useRefreshPriceLists()
  return useMutation({
    mutationFn: ({ file, ...where }: PriceUpload) => {
      const form = new FormData()
      form.append('file', file)
      return api.upload<PriceImportResult>(uploadPath(where), form)
    },
    onSuccess: (result) => (result.rowsImported ? refresh() : undefined),
  })
}

/** Adds one price typed into the form. */
export function useAddPrice() {
  const refresh = useRefreshPriceLists()
  return useMutation({
    mutationFn: (price: NewPrice) =>
      api.post<MarketPrice>('/api/admin/prices/market-prices', price),
    onSuccess: () => refresh(),
  })
}

export type PriceCorrectionValues = components['schemas']['CorrectPriceRequest']

/** Corrects a saved price (unit and prices only). The server records who, when and why. */
export function useCorrectPrice() {
  const refresh = useRefreshPriceLists()
  return useMutation({
    mutationFn: ({ id, ...values }: PriceCorrectionValues & { id: number }) =>
      api.patch<MarketPrice>(`/api/admin/prices/market-prices/${id}`, values),
    onSuccess: () => refresh(),
  })
}
