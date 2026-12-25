// The user's own application to work as a dealer or officer (ATC-008).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { useSessionStore } from '../../../stores/session'

type Schemas = components['schemas']
export type Application = Schemas['ApplicationResponse']
export type ApplicationValues =
  | { role: 'DEALER'; values: Schemas['SaveDealerApplicationRequest'] }
  | { role: 'OFFICER'; values: Schemas['SaveOfficerApplicationRequest'] }

const URL = '/api/accounts/application'
const KEY = ['accounts', 'application'] as const

/** null = this user did not sign up as a dealer or officer */
export function useApplication() {
  return useQuery({
    queryKey: KEY,
    queryFn: async ({ signal }) => {
      try {
        return await api.get<Application>(URL, signal)
      } catch (error) {
        if (error instanceof ApiError && error.status === 404) return null
        throw error
      }
    },
    // The user opens this page to see whether there is a decision
    staleTime: 0,
  })
}

/** Saves the details and asks an administrator to decide about them. */
export function useSaveApplication() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ role, values }: ApplicationValues) =>
      api.put<Application>(`${URL}/${role.toLowerCase()}`, values),
    onSuccess: (application) => {
      queryClient.setQueryData(KEY, application)
      useSessionStore.setState(({ user }) => ({
        user: user && { ...user, fullName: application.fullName },
      }))
    },
    // 409: approved in the meantime, so show what is true now
    onError: () => queryClient.invalidateQueries({ queryKey: KEY }),
    networkMode: 'always',
  })
}
