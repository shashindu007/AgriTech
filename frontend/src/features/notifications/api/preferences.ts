// Which notifications the signed-in user wants (ATC-086, ATC-087, ATC-088). In the
// app everything is on until they switch it off; emails are off until they switch them on. Push
// messages go to the devices they turned on (./push.ts).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Preferences = components['schemas']['PreferencesResponse']
export type PreferenceChoices = components['schemas']['SavePreferencesRequest']

const URL = '/api/notifications/preferences'
const PREFERENCES = ['notifications', 'preferences'] as const

export function usePreferences() {
  return useQuery({
    queryKey: PREFERENCES,
    queryFn: ({ signal }) => api.get<Preferences>(URL, signal),
  })
}

export function useSavePreferences() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (choices: PreferenceChoices) => api.put<Preferences>(URL, choices),
    onSuccess: (preferences) => queryClient.setQueryData(PREFERENCES, preferences),
    networkMode: 'always',
  })
}

/** Stops every email with the code of the link in one of them, without signing in (ATC-087). */
export function useStopEmails() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (code: string) =>
      api.post<void>(`/api/notifications/unsubscribe?code=${encodeURIComponent(code)}`),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: PREFERENCES }),
    networkMode: 'always',
  })
}
