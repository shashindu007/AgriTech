// Sign-up (ATC-001, ATC-007, ATC-008): the district list for the form, and creating the account. Both are
// open without a token. Types come from the backend's OpenAPI description, never written by hand.
import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type RegisterFormOptions = components['schemas']['RegisterFormOptionsResponse']
export type NewAccount = components['schemas']['NewAccount']
export type NewFarmer = components['schemas']['RegisterFarmerRequest']
export type NewBuyer = components['schemas']['RegisterBuyerRequest']
export type NewDealer = components['schemas']['RegisterDealerRequest']
export type NewOfficer = components['schemas']['RegisterOfficerRequest']
export type RegisteredUser = components['schemas']['RegisteredUserResponse']

/** Who signs up, with what the server needs for that kind of account */
export type NewUser =
  | { kind: 'FARMER'; details: NewFarmer }
  | { kind: 'BUYER'; details: NewBuyer }
  | { kind: 'DEALER'; details: NewDealer }
  | { kind: 'OFFICER'; details: NewOfficer }

const REGISTER_URL = {
  FARMER: '/api/accounts/register',
  BUYER: '/api/accounts/register/buyer',
  DEALER: '/api/accounts/register/dealer',
  OFFICER: '/api/accounts/register/officer',
} as const

/**
 * The districts still offered. They hardly ever change, so they are kept for a day. Without
 * internet the request must fail, not wait, so the user sees a message instead of a disabled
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
 * Creates the account. No token comes back: the user signs in next (ATC-002). Without internet
 * it fails at once with a message, instead of waiting and creating the account later by itself.
 */
export function useRegister() {
  return useMutation({
    mutationFn: ({ kind, details }: NewUser) =>
      api.post<RegisteredUser>(REGISTER_URL[kind], details),
    networkMode: 'always',
  })
}
