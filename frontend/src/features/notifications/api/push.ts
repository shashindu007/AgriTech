// Push messages on this phone or computer (ATC-088, docs/notifications.md).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { readPush, turnOffPush, turnOnPush, type PushDevice } from '../../../lib/push'

const KEY = ['notifications', 'push-key'] as const
const DEVICE = ['notifications', 'push-device'] as const
const SUBSCRIPTIONS = '/api/notifications/push-subscriptions'

const saveOnServer = (subscription: PushSubscription | undefined) =>
  subscription && api.post<void>(SUBSCRIPTIONS, subscription.toJSON())

/** The public key of the server; null when this server cannot send push messages. */
export function usePushKey(): string | null {
  const key = useQuery({
    queryKey: KEY,
    queryFn: ({ signal }) =>
      api.get<components['schemas']['PushKeyResponse']>('/api/notifications/push-key', signal),
    staleTime: Infinity,
  })
  return key.data?.publicKey ?? null
}

/**
 * How it is on this device. When it is on, the server hears about it again: it may have forgotten
 * this browser, for example because it keeps only the ten newest of each user.
 */
export function usePushDevice(serverKey: string) {
  return useQuery({
    queryKey: DEVICE,
    queryFn: async () => {
      const device = await readPush(serverKey)
      // Only a repair: without internet the page still shows how it is on this device
      await saveOnServer(device.subscription)?.catch(() => {})
      return device.state
    },
    // The user may come back from the settings of the browser
    staleTime: 0,
    networkMode: 'always',
  })
}

export function useTurnOnPush(serverKey: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (): Promise<PushDevice> => {
      const device = await turnOnPush(serverKey)
      try {
        await saveOnServer(device.subscription)
      } catch (error) {
        // Never "on" here while the server does not know this browser
        await turnOffPush()
        throw error
      }
      return device
    },
    onSuccess: ({ state }) => queryClient.setQueryData(DEVICE, state),
    networkMode: 'always',
  })
}

export function useTurnOffPush() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async () => {
      const endpoint = await turnOffPush()
      if (endpoint) {
        // When this fails the browser is off all the same, and the server finds out by itself
        await api.delete(SUBSCRIPTIONS, { endpoint }).catch(() => {})
      }
    },
    onSuccess: () => queryClient.setQueryData(DEVICE, 'off'),
    networkMode: 'always',
  })
}
