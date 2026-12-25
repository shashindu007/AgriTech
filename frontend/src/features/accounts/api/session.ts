// Signing in and out (ATC-002). Both throw away everything that was loaded before, so on a shared
// phone the next person never sees the data of the last one.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { useSessionStore } from '../../../stores/session'

type SignInDetails = components['schemas']['SignInRequest']
type SignedIn = components['schemas']['SignedInResponse']

export function useSignIn() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (details: SignInDetails) => api.post<SignedIn>('/api/accounts/sign-in', details),
    onSuccess: ({ accessToken, user }) => {
      if (accessToken && user) {
        queryClient.clear()
        useSessionStore.getState().signIn(accessToken, user)
      }
    },
    networkMode: 'always',
  })
}

/**
 * Ends the session on the server too. If the server is not reached, the user stays signed in and
 * sees a message: the cookie would still be valid, so saying "signed out" would be wrong.
 */
export function useSignOut() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<void>('/api/accounts/auth/sign-out'),
    onSuccess: () => {
      useSessionStore.getState().clear()
      queryClient.clear()
    },
    networkMode: 'always',
  })
}
