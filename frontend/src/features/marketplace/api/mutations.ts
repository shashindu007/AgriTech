// Changes to the signed-in farmer's listings (ATC-054).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { listingKeys, type Listing } from './queries'

export type NewListing = components['schemas']['CreateListingRequest']

/** Saves a draft listing. */
export function useCreateListing() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (listing: NewListing) => api.post<Listing>('/api/marketplace/listings', listing),
    // Also after an error: less of the harvest may be left than the form shows
    onSettled: () => queryClient.invalidateQueries({ queryKey: listingKeys.all }),
  })
}
