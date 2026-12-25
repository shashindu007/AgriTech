// The signed-in buyer's own profile and the request to be verified (ATC-007).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { useSessionStore } from '../../../stores/session'
import { PRIVACY_KEY } from './privacy'

export type BuyerProfile = components['schemas']['BuyerProfileResponse']
export type BuyerProfileValues = components['schemas']['SaveBuyerProfileRequest']
export type Verification = components['schemas']['VerificationResponse']

const URL = '/api/accounts/buyer-profile'
const KEY = ['accounts', 'buyer-profile'] as const

/** null = nothing saved yet, for example when an administrator gave the role */
export function useBuyerProfile() {
  return useQuery({
    queryKey: KEY,
    queryFn: async ({ signal }) => {
      try {
        return await api.get<BuyerProfile>(URL, signal)
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null
        throw error
      }
    },
  })
}

export function useSaveBuyerProfile() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: BuyerProfileValues) => api.put<BuyerProfile>(URL, values),
    onSuccess: (profile) => {
      queryClient.setQueryData(KEY, profile)
      // What others may see shows the new details
      void queryClient.invalidateQueries({ queryKey: PRIVACY_KEY })
      // The same name is shown for the signed-in user
      useSessionStore.setState(({ user }) => ({
        user: user && { ...user, fullName: profile.fullName },
      }))
    },
    networkMode: 'always',
  })
}

export function useRequestBuyerVerification() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<BuyerProfile>(`${URL}/verification-request`),
    onSuccess: (profile) => queryClient.setQueryData(KEY, profile),
    // 409: asked on another phone, so show what is true now
    onError: () => queryClient.invalidateQueries({ queryKey: KEY }),
    networkMode: 'always',
  })
}
