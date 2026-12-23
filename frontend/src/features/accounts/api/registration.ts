// Farmer sign-up (ATC-001): the district list for the form, and creating the account. Both are
// open without a token. Types come from the backend's OpenAPI description, never written by hand.
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type RegisterFormOptions = components['schemas']['RegisterFormOptionsResponse']
export type NewFarmer = components['schemas']['RegisterFarmerRequest']
export type RegisteredUser = components['schemas']['RegisteredUserResponse']

/**
 * The districts still offered. They hardly ever change, so they are kept for a day. Without
 * internet the request must fail, not wait, so the farmer sees a message instead of a disabled
 * list; it asks again when the internet is back.
 */
export function useRegisterFormOptions() {
  return useQuery({
    queryKey: ['accounts', 'register-form-options'],
    queryFn: ({ signal }) =>
      api.get<RegisterFormOptions>('/api/accounts/register/form-options', signal),
    staleTime: 24 * 60 * 60 * 1000,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * Creates the account. No token comes back: the farmer signs in next (ATC-002). Without internet
 * it fails at once with a message, instead of waiting and creating the account later by itself.
 */
export function useRegister() {
  return useMutation({
    mutationFn: (farmer: NewFarmer) => api.post<RegisteredUser>('/api/accounts/register', farmer),
    networkMode: 'always',
  })
}
