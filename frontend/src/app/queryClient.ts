// One shared TanStack Query "brain" for the whole app: it caches server data and retries failures.
import { QueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/client'

// A 4xx answer (bad input, not allowed, not found) will not change if we ask again, so do not retry it.
// Network problems and 5xx errors get up to 2 more tries.
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status >= 400 && error.status < 500) {
    return false
  }
  return failureCount < 2
}

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: shouldRetry,
        // Data counts as fresh for 30 seconds, so moving between screens does not refetch at once.
        staleTime: 30_000,
      },
      mutations: {
        // Saving something is never repeated by itself: the user decides to try again.
        retry: false,
      },
    },
  })
}
