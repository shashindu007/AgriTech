// Reports, decisions and suspended accounts (ATC-092) and all listings (ATC-093) for administrators. Only administrators may
// call these (the server checks).
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

type Schemas = components['schemas']
export type ReportCase = Schemas['ReportCaseResponse']
export type CaseListing = Schemas['CaseListingResponse']
export type ReportedUser = Schemas['ReportedUserResponse']
export type ReportedListing = Schemas['ReportedListingResponse']
export type HandledAction = Schemas['ModerationActionResponse']
export type SuspendedUser = Schemas['SuspendedUserResponse']
export type ModeratedListing = Schemas['ModerationListingResponse']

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

export const LISTING_STATUSES = ['ACTIVE', 'PAUSED', 'SOLD_OUT', 'HIDDEN', 'REMOVED'] as const
export type ListingStatus = (typeof LISTING_STATUSES)[number]

/** Listings of all farmers in a status. An empty text finds all of them. */
export function useModeratedListings(status: ListingStatus, text: string, page: number) {
  const search = new URLSearchParams({ status, q: text, page: String(page) })
  return useQuery({
    queryKey: [...KEY, 'listings', status, text, page],
    queryFn: ({ signal }) =>
      api.get<PageOf<ModeratedListing>>(`${PATH}/listings?${search}`, signal),
    placeholderData: keepPreviousData,
  })
}

/** How many cases wait, for the start page of administrators */
export function useModerationCounts() {
  return useQuery({
    queryKey: [...KEY, 'counts'],
    queryFn: ({ signal }) => api.get<Schemas['ModerationCountsResponse']>(`${PATH}/counts`, signal),
  })
}

export type ReportDecision =
  'DISMISS' | 'WARN' | 'HIDE_LISTING' | 'REMOVE_LISTING' | 'ALREADY_HANDLED' | 'SUSPEND_USER'
export type ListingAction = 'HIDE_LISTING' | 'REMOVE_LISTING' | 'SHOW_AGAIN'

/** The ID is the one of the report, the listing or the user. */
export type Moderation = { id: number; reason: string } & (
  | { about: 'REPORT'; action: ReportDecision; listingId?: number }
  | { about: 'LISTING'; action: ListingAction }
  | { about: 'USER'; action: 'LIFT_SUSPENSION' }
)

const LISTING_PATHS = {
  HIDE_LISTING: 'hide',
  REMOVE_LISTING: 'remove',
  SHOW_AGAIN: 'show-again',
} as const

function send({ id, reason, ...what }: Moderation) {
  switch (what.about) {
    case 'LISTING':
      return api.post<void>(`${PATH}/listings/${id}/${LISTING_PATHS[what.action]}`, { reason })
    case 'USER':
      return api.post<void>(`${PATH}/users/${id}/lift-suspension`, { reason })
    case 'REPORT':
      return api.post<void>(`${PATH}/reports/${id}/decision`, {
        decision: what.action,
        listingId: what.listingId,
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
