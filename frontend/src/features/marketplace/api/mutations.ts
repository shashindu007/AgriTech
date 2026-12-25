// Changes to the signed-in farmer's listings (ATC-054, ATC-056), and a buyer's offers (ATC-063).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { listingKeys, useReloadListings, type Listing } from './queries'

export type NewListing = components['schemas']['CreateListingRequest']
export type ListingChange = components['schemas']['UpdateListingRequest']
export type NewOffer = components['schemas']['CreateOfferRequest']
export type Offer = components['schemas']['OfferResponse']
export type StatusChange = components['schemas']['ChangeListingStatusRequest']

/** Saves a draft listing. */
export function useCreateListing() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (listing: NewListing) => api.post<Listing>('/api/marketplace/listings', listing),
    // Also after an error: less of the harvest may be left than the form shows
    onSettled: () => queryClient.invalidateQueries({ queryKey: listingKeys.all }),
  })
}

/** Changes the quantity, and the ready date of planned produce (ATC-056). */
export function useUpdateListing(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (change: ListingChange) =>
      api.put<Listing>(`/api/marketplace/listings/${String(id)}`, change),
    // Also after an error: the listing may have been changed on another phone
    onSettled: () => queryClient.invalidateQueries({ queryKey: listingKeys.all }),
  })
}

/** Publishes, pauses or closes a listing (ATC-056). */
export function useChangeListingStatus(id: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (change: StatusChange) =>
      api.post<Listing>(`/api/marketplace/listings/${String(id)}/status`, change),
    onSettled: () => queryClient.invalidateQueries({ queryKey: listingKeys.all }),
  })
}

/**
 * Sends an offer on a listing (ATC-063). Without internet it must fail with a message: an offer that
 * waits and goes out later, unseen, would surprise the buyer.
 */
export function useSubmitOffer(listingId: number) {
  const reloadListings = useReloadListings()
  return useMutation({
    mutationFn: (offer: NewOffer) =>
      api.post<Offer>(`/api/marketplace/listings/${String(listingId)}/offers`, offer),
    networkMode: 'always',
    onError: (error) => {
      // Less may be left than the card shows, or the farmer changed the smallest quantity. After a 404
      // the form does it when it closes: the listing leaves the list, and the message with it.
      if (error instanceof ApiError && (error.status === 400 || error.code === 'CONFLICT')) {
        void reloadListings()
      }
    },
  })
}
