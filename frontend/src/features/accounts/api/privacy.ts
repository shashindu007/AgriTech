// What the signed-in user lets the people they trade with see (ATC-006). Private by default.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Privacy = components['schemas']['PrivacyResponse']
export type PrivacyChoices = components['schemas']['PrivacyRequest']

const URL = '/api/accounts/me/privacy'
/** Saving a profile changes the details in the preview, so it loads this again */
export const PRIVACY_KEY = ['accounts', 'privacy'] as const

export function usePrivacy() {
  return useQuery({
    queryKey: PRIVACY_KEY,
    queryFn: ({ signal }) => api.get<Privacy>(URL, signal),
  })
}

export function useSavePrivacy() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (choices: PrivacyChoices) => api.put<Privacy>(URL, choices),
    onSuccess: (privacy) => queryClient.setQueryData(PRIVACY_KEY, privacy),
    networkMode: 'always',
  })
}
