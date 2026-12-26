// A forgotten password (ATC-003). Both requests work without signing in.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { useSessionStore } from '../../../stores/session'

type ResetLinkRequest = components['schemas']['PasswordResetRequest']
type NewPasswordRequest = components['schemas']['NewPasswordRequest']

/** The server answers the same for every email, so success never says whether an account exists */
export function useRequestResetLink() {
  return useMutation({
    mutationFn: (request: ResetLinkRequest) =>
      api.post<void>('/api/accounts/password-reset/request', request),
    networkMode: 'always',
  })
}

/**
 * The server ends every session of the account. If someone is signed in in this browser, they
 * are signed out here too, and what was loaded for them is thrown away.
 */
export function useChoosePassword() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: NewPasswordRequest) =>
      api.post<void>('/api/accounts/password-reset/confirm', request),
    onSuccess: () => {
      useSessionStore.getState().clear()
      queryClient.clear()
    },
    networkMode: 'always',
  })
}
