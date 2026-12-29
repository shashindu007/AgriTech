// Which notifications the signed-in user wants (ATC-086). Everything is on until they switch it off.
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
