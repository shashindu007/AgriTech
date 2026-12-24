// Announcements (ATC-095): what a user sees, and what administrators publish, correct and end. The
// server chooses what is for a user and records who changed what, when and why.
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Announcement = components['schemas']['AnnouncementResponse']
export type AdminAnnouncement = components['schemas']['AdminAnnouncementResponse']
export type AdminAnnouncementList = components['schemas']['AdminAnnouncementListResponse']
export type NewAnnouncement = components['schemas']['CreateAnnouncementRequest']
export type CorrectedAnnouncement = components['schemas']['CorrectAnnouncementRequest']
export type AudienceRole = NonNullable<Announcement['role']>

const ADMIN_PATH = '/api/admin/announcements'

const keys = {
  all: ['announcements'] as const,
  mine: ['announcements', 'mine'] as const,
  admin: (page: number) => ['announcements', 'admin', { page }] as const,
}

/** The announcements that are for me now, the newest first */
export function useAnnouncements() {
  return useQuery({
    queryKey: keys.mine,
    queryFn: ({ signal }) => api.get<Announcement[]>('/api/guidance/announcements', signal),
  })
}

/** One page of all announcements, for administrators */
export function useAdminAnnouncements(page: number) {
  return useQuery({
    queryKey: keys.admin(page),
    queryFn: ({ signal }) => api.get<AdminAnnouncementList>(`${ADMIN_PATH}?page=${page}`, signal),
    placeholderData: keepPreviousData,
  })
}

/** A refused change loads the lists again too: somebody else may have changed the announcement. */
function useRefresh() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: keys.all })
}

export function usePublishAnnouncement() {
  const refresh = useRefresh()
  return useMutation({
    mutationFn: (announcement: NewAnnouncement) =>
      api.post<AdminAnnouncement>(ADMIN_PATH, announcement),
    onSuccess: () => refresh(),
  })
}

export function useCorrectAnnouncement(id: number) {
  const refresh = useRefresh()
  return useMutation({
    mutationFn: (announcement: CorrectedAnnouncement) =>
      api.put<AdminAnnouncement>(`${ADMIN_PATH}/${id}`, announcement),
    onSettled: () => refresh(),
  })
}

export function useEndAnnouncement(id: number) {
  const refresh = useRefresh()
  return useMutation({
    mutationFn: (reason: string) =>
      api.post<AdminAnnouncement>(`${ADMIN_PATH}/${id}/end`, { reason }),
    onSettled: () => refresh(),
  })
}
