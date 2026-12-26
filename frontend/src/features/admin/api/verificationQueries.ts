// The verification queues of administrators (ATC-090, ATC-091). Only administrators may call these
// (the server checks).
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type VerificationItem = components['schemas']['VerificationItemResponse']
type VerificationPage = components['schemas']['VerificationPageResponse']
type VerificationCounts = components['schemas']['VerificationCountsResponse']

export type VerificationType = 'DEALER_OFFICER' | 'FARMER' | 'BUYER'
export type VerificationStatus = 'PENDING' | 'APPROVED'

const PATH = '/api/admin/verifications'
const KEY = ['admin', 'verifications'] as const

export function useVerifications(type: VerificationType, status: VerificationStatus, page: number) {
  return useQuery({
    queryKey: [...KEY, type, status, page],
    queryFn: ({ signal }) =>
      api.get<VerificationPage>(`${PATH}?type=${type}&status=${status}&page=${page}`, signal),
    placeholderData: keepPreviousData,
  })
}

/** How many requests wait, for the tabs and the start page of administrators */
export function useVerificationCounts() {
  return useQuery({
    queryKey: [...KEY, 'counts'],
    queryFn: ({ signal }) => api.get<VerificationCounts>(`${PATH}/counts`, signal),
  })
}

export type Decision =
  { id: number; action: 'approve' } | { id: number; action: 'reject' | 'remove'; reason: string }

/** Approves, refuses or removes. The lists and counts load again, also after a refusal. */
export function useDecideVerification() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (decision: Decision) =>
      api.post<void>(
        `${PATH}/${decision.id}/${decision.action}`,
        decision.action === 'approve' ? undefined : { reason: decision.reason },
      ),
    onSettled: () => client.invalidateQueries({ queryKey: KEY }),
  })
}
