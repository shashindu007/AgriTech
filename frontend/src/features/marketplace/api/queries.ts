// Reads the signed-in farmer's listings (ATC-054) and the produce search (ATC-057). Types come from
// the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'

export type FoundListing = components['schemas']['FoundListingResponse']
export type ListingSearch = components['schemas']['ListingSearchResponse']
export type Listing = components['schemas']['ListingResponse']
export type ListingSources = components['schemas']['ListingSourcesResponse']
export type HarvestStock = components['schemas']['HarvestStock']
export type GrowingCrop = components['schemas']['GrowingCrop']

export const listingKeys = {
  all: ['marketplace', 'listings'] as const,
  mine: ['marketplace', 'listings', 'mine'] as const,
  sources: ['marketplace', 'listings', 'sources'] as const,
  search: (text: string, page: number) =>
    ['marketplace', 'listings', 'search', text, page] as const,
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

/**
 * One page of the active listings that match the text; without text, all of them. While the next
 * page loads, the current one stays on screen. A new text starts empty, so old results never look
 * like the answer to it. Without internet it must fail with a message, not wait.
 *
 * @param page the page number, from 0
 */
export function useListingSearch(text: string, page: number) {
  const params = new URLSearchParams({ q: text, page: String(page) })
  return useQuery({
    queryKey: listingKeys.search(text, page),
    queryFn: ({ signal }) =>
      api.get<ListingSearch>(`/api/marketplace/listings?${params.toString()}`, signal),
    placeholderData: (previous, previousQuery) =>
      previousQuery?.queryKey[3] === text ? previous : undefined,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}
