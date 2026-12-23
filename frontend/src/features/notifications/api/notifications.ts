// The signed-in user's own notifications (ATC-085). Types come from the backend's OpenAPI
// description, never written by hand.
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { useSessionStore } from '../../../stores/session'

export type Notification = components['schemas']['NotificationResponse']
type NotificationList = components['schemas']['NotificationListResponse']
type UnreadCount = components['schemas']['UnreadCountResponse']

const URL = '/api/notifications/notifications'
const LIST = ['notifications', 'list'] as const
const UNREAD = ['notifications', 'unread'] as const

/** How often an open page asks for news */
const EVERY_MINUTE = 60_000

/** 0 while loading, after a problem and when nobody is signed in: the bell is only an extra. */
export function useUnreadCount(): number {
  const signedIn = useSessionStore((state) => state.status === 'signedIn')
  const count = useQuery({
    queryKey: UNREAD,
    queryFn: ({ signal }) => api.get<UnreadCount>(`${URL}/unread-count`, signal),
    enabled: signedIn,
    refetchInterval: EVERY_MINUTE,
  })
  return (signedIn && count.data?.unread) || 0
}

export function useNotifications(page: number) {
  return useQuery({
    queryKey: [...LIST, page],
    queryFn: ({ signal }) => api.get<NotificationList>(`${URL}?page=${page}`, signal),
    placeholderData: keepPreviousData,
    // The user opens this page to see what is new
    staleTime: 0,
  })
}

/** Marks one notification as read, or all up to the newest one the user saw. */
export function useMarkRead() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (what: { id: number } | { upToId: number }) =>
      'id' in what
        ? api.post<UnreadCount>(`${URL}/${what.id}/read`)
        : api.post<UnreadCount>(`${URL}/read-all?upToId=${what.upToId}`),
    onSuccess: (count) => {
      queryClient.setQueryData(UNREAD, count)
      return queryClient.invalidateQueries({ queryKey: LIST })
    },
  })
}
