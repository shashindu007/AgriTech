// Reports about a listing or its seller (ATC-062). The admin module of the server keeps them.
import { useMutation } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type NewReport = components['schemas']['CreateReportRequest']

/** Without internet it must fail with a message, not wait and send the report later. */
export function useSendReport() {
  return useMutation({
    mutationFn: (report: NewReport) => api.post('/api/admin/reports', report),
    networkMode: 'always',
  })
}
