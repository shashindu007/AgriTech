// Reads the signed-in farmer's listings (ATC-054), the produce search (ATC-057, ATC-058), one listing
// for buyers (ATC-059), a buyer's open offer on it (ATC-064), all offers for its farmer (ATC-065),
// all offers of a buyer (ATC-073) and the orders of the signed-in user (ATC-070).
// Types come from the backend's OpenAPI description (npm run generate:api), never written by hand.
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import type { ListingFilters, ListingSort } from '../hooks/useMarketAddress'
import type { OfferStatus } from '../hooks/useOffersAddress'

export type FoundListing = components['schemas']['FoundListingResponse']
export type ListingSearch = components['schemas']['ListingSearchResponse']
export type ListingFilterOptions = components['schemas']['ListingFilterOptionsResponse']
export type FilterChoice = components['schemas']['FilterChoice']
export type Listing = components['schemas']['ListingResponse']
export type ListingSources = components['schemas']['ListingSourcesResponse']
export type ReceivedOffer = components['schemas']['ReceivedOfferResponse']
export type ReceivedOffers = components['schemas']['ReceivedOffersResponse']
export type Offer = components['schemas']['OfferResponse']
export type MyOffer = components['schemas']['MyOfferResponse']
export type MyOffers = components['schemas']['MyOffersResponse']
export type Order = components['schemas']['OrderResponse']
export type OrderStatus = NonNullable<Order['status']>
export type OrderDetails = components['schemas']['OrderDetailsResponse']
export type MyOrders = components['schemas']['MyOrdersResponse']
export type HarvestStock = components['schemas']['HarvestStock']
export type GrowingCrop = components['schemas']['GrowingCrop']

export const listingKeys = {
  all: ['marketplace', 'listings'] as const,
  mine: ['marketplace', 'listings', 'mine'] as const,
  sources: ['marketplace', 'listings', 'sources'] as const,
  filterOptions: ['marketplace', 'listings', 'filter-options'] as const,
  details: (id: number | undefined) => ['marketplace', 'listings', 'details', id] as const,
  search: (question: string, page: number) =>
    ['marketplace', 'listings', 'search', question, page] as const,
}

/** Links to photos work for 10 minutes, so a screen that shows them asks again before that. */
const NEW_PHOTO_LINKS_MS = 8 * 60 * 1000

export const offerKeys = {
  all: ['marketplace', 'offers'] as const,
  mine: (listingId: number) => ['marketplace', 'offers', 'mine', listingId] as const,
  list: (status: OfferStatus, page: number) =>
    ['marketplace', 'offers', 'list', status, page] as const,
  received: (listingId: number | undefined) =>
    ['marketplace', 'offers', 'received', listingId] as const,
}

export const orderKeys = {
  all: ['marketplace', 'orders'] as const,
  lists: ['marketplace', 'orders', 'mine'] as const,
  mine: (status: OrderStatus | undefined, page: number) =>
    ['marketplace', 'orders', 'mine', status, page] as const,
  details: (id: number | undefined) => ['marketplace', 'orders', 'details', id] as const,
}

/** Loads every list of listings on the screen again. */
export function useReloadListings() {
  const queryClient = useQueryClient()
  return () => queryClient.invalidateQueries({ queryKey: listingKeys.all })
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
 * One page of the active listings that match the text and the filters. While the next page loads,
 * the current one stays on screen. A new text, filter or order starts empty, so old results never
 * look like the answer to it. Without internet it must fail with a message, not wait.
 *
 * @param page the page number, from 0
 */
export function useListingSearch(
  text: string,
  filters: ListingFilters,
  sort: ListingSort,
  page: number,
) {
  const params = new URLSearchParams({ q: text, sort })
  Object.entries(filters).forEach(([name, value]) => params.set(name, String(value)))
  const question = params.toString()
  return useQuery({
    queryKey: listingKeys.search(question, page),
    queryFn: ({ signal }) =>
      api.get<ListingSearch>(`/api/marketplace/listings?${question}&page=${String(page)}`, signal),
    placeholderData: (previous, previousQuery) =>
      previousQuery?.queryKey[3] === question ? previous : undefined,
    refetchInterval: NEW_PHOTO_LINKS_MS,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * One listing that is for sale now. Without internet it must fail with a message, not wait.
 *
 * @param id undefined when the page address has no valid ID: then nothing is asked
 */
export function useListingDetails(id: number | undefined) {
  return useQuery({
    queryKey: listingKeys.details(id),
    queryFn: ({ signal }) =>
      api.get<FoundListing>(`/api/marketplace/listings/${String(id)}`, signal),
    enabled: id !== undefined,
    refetchInterval: NEW_PHOTO_LINKS_MS,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/** My open offers on a listing: one or none. Without internet it must fail, not wait. */
export function useMyOpenOffers(listingId: number) {
  return useQuery({
    queryKey: offerKeys.mine(listingId),
    queryFn: ({ signal }) =>
      api.get<Offer[]>(`/api/marketplace/listings/${String(listingId)}/offers/mine`, signal),
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * One page of my offers in a status, and how many I have in every status. While another page or
 * status loads, the earlier answer stays, so the buttons with the counts do not jump. The farmer can
 * answer at any time, so it is always asked again. Without internet it must fail, not wait.
 *
 * @param page the page number, from 0
 */
export function useMyOffers(status: OfferStatus, page: number) {
  return useQuery({
    queryKey: offerKeys.list(status, page),
    queryFn: ({ signal }) =>
      api.get<MyOffers>(
        `/api/marketplace/offers/mine?status=${status}&page=${String(page)}`,
        signal,
      ),
    placeholderData: (previous) => previous,
    staleTime: 0,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * One of the farmer's listings with all its open offers (ATC-065). Without internet it must fail, not
 * wait.
 *
 * @param listingId undefined when the page address has no valid ID: then nothing is asked
 */
export function useReceivedOffers(listingId: number | undefined) {
  return useQuery({
    queryKey: offerKeys.received(listingId),
    queryFn: ({ signal }) =>
      api.get<ReceivedOffers>(`/api/marketplace/listings/${String(listingId)}/offers`, signal),
    enabled: listingId !== undefined,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * One page of my orders, the newest first (ATC-070). The other side can change them at any time, so
 * they are asked again whenever the user comes back. Without internet it must fail, not wait.
 *
 * @param status undefined for all of them
 * @param page the page number, from 0
 */
export function useMyOrders(status: OrderStatus | undefined, page: number) {
  const params = new URLSearchParams({ page: String(page), ...(status && { status }) })
  return useQuery({
    queryKey: orderKeys.mine(status, page),
    queryFn: ({ signal }) =>
      api.get<MyOrders>(`/api/marketplace/orders?${params.toString()}`, signal),
    placeholderData: (previous) => previous,
    staleTime: 0,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/**
 * One of my orders with its history (ATC-070).
 *
 * @param id undefined when the page address has no valid ID: then nothing is asked
 */
export function useOrder(id: number | undefined) {
  return useQuery({
    queryKey: orderKeys.details(id),
    queryFn: ({ signal }) => api.get<OrderDetails>(`/api/marketplace/orders/${String(id)}`, signal),
    enabled: id !== undefined,
    staleTime: 0,
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}

/** The crops, districts and grades that are for sale now, for the filters. */
export function useListingFilterOptions() {
  return useQuery({
    queryKey: listingKeys.filterOptions,
    queryFn: ({ signal }) =>
      api.get<ListingFilterOptions>('/api/marketplace/listings/filter-options', signal),
    networkMode: 'always',
    refetchOnReconnect: true,
  })
}
