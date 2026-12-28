// Reports, decisions and suspended accounts for administrators (ATC-092). Only administrators may
// call these (the server checks).
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

type Schemas = components['schemas']
export type ReportCase = Schemas['ReportCaseResponse']
export type ReportedUser = Schemas['ReportedUserResponse']
export type ReportedListing = Schemas['ReportedListingResponse']
export type HandledAction = Schemas['ModerationActionResponse']
export type SuspendedUser = Schemas['SuspendedUserResponse']

/** One page of a list, with only what the screen uses */
export type PageOf<T> = { items?: T[]; totalPages?: number }

const PATH = '/api/admin/moderation'
const KEY = ['admin', 'moderation'] as const

function useList<T>(name: 'cases' | 'actions' | 'suspended-users', page: number) {
  return useQuery({
    queryKey: [...KEY, name, page],
    queryFn: ({ signal }) => api.get<PageOf<T>>(`${PATH}/${name}?page=${page}`, signal),
    placeholderData: keepPreviousData,
  })
}

export const useReportCases = (page: number) => useList<ReportCase>('cases', page)
export const useHandledActions = (page: number) => useList<HandledAction>('actions', page)
export const useSuspendedUsers = (page: number) => useList<SuspendedUser>('suspended-users', page)

/** How many cases wait, for the start page of administrators */
export function useModerationCounts() {
  return useQuery({
    queryKey: [...KEY, 'counts'],
    queryFn: ({ signal }) => api.get<Schemas['ModerationCountsResponse']>(`${PATH}/counts`, signal),
  })
}

export type ReportDecision = 'DISMISS' | 'WARN' | 'HIDE_LISTING' | 'SUSPEND_USER'
export type Moderation = { id: number; reason: string } & (
  { action: ReportDecision; listingId?: number } | { action: 'SHOW_AGAIN' | 'LIFT_SUSPENSION' }
)

function send(moderation: Moderation) {
  const { id, action, reason } = moderation
  switch (action) {
    case 'SHOW_AGAIN':
      return api.post<void>(`${PATH}/listings/${id}/show-again`, { reason })
    case 'LIFT_SUSPENSION':
      return api.post<void>(`${PATH}/users/${id}/lift-suspension`, { reason })
    default:
      return api.post<void>(`${PATH}/reports/${id}/decision`, {
        decision: action,
        listingId: moderation.listingId,
        reason,
      })
  }
}

/** Every list and the count load again, also after a refusal. */
export function useModerate() {
  const client = useQueryClient()
  return useMutation({
    mutationFn: send,
    onSettled: () => client.invalidateQueries({ queryKey: KEY }),
  })
}
