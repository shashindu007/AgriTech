// The signed-in farmer's own profile (ATC-004).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { useSessionStore } from '../../../stores/session'
import { PRIVACY_KEY } from './privacy'

export type FarmerProfile = components['schemas']['FarmerProfileResponse']
export type SaveFarmerProfile = components['schemas']['SaveFarmerProfileRequest']

const URL = '/api/accounts/farmer-profile'
const KEY = ['accounts', 'farmer-profile'] as const

/** null = nothing saved yet, for example when an administrator gave the role */
export function useFarmerProfile() {
  return useQuery({
    queryKey: KEY,
    queryFn: async ({ signal }) => {
      try {
        return await api.get<FarmerProfile>(URL, signal)
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null
        throw error
      }
    },
  })
}

export function useSaveFarmerProfile() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (values: SaveFarmerProfile) => api.put<FarmerProfile>(URL, values),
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
