// Reads the signed-in farmer's listings (ATC-054). Types come from the backend's OpenAPI
// description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type Listing = components['schemas']['ListingResponse']
export type ListingSources = components['schemas']['ListingSourcesResponse']
export type HarvestStock = components['schemas']['HarvestStock']
export type GrowingCrop = components['schemas']['GrowingCrop']

export const listingKeys = {
  all: ['marketplace', 'listings'] as const,
  mine: ['marketplace', 'listings', 'mine'] as const,
  sources: ['marketplace', 'listings', 'sources'] as const,
}

/** My listings in every status, the newest first. */
export function useMyListings() {
  return useQuery({
    queryKey: listingKeys.mine,
    queryFn: ({ signal }) => api.get<Listing[]>('/api/marketplace/listings/mine', signal),
  })
}

/**
 * My harvests with something left to list, and my active crops. Always asked again when the form
 * opens, because a harvest may have been added on the My crops page.
 */
export function useListingSources() {
  return useQuery({
    queryKey: listingKeys.sources,
    queryFn: ({ signal }) => api.get<ListingSources>('/api/marketplace/listings/sources', signal),
    staleTime: 0,
  })
}
