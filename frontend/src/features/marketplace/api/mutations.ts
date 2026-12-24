// Changes to the signed-in farmer's listings (ATC-054, ATC-056), and a buyer's offers (ATC-063,
// ATC-064).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import { listingKeys, offerKeys, type Listing, type Offer } from './queries'

export type { Offer }

export type NewListing = components['schemas']['CreateListingRequest']
export type ListingChange = components['schemas']['UpdateListingRequest']
export type OfferInput = components['schemas']['CreateOfferRequest']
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
 * Sends a new offer on a listing (ATC-063), or changes an open one (ATC-064). Without internet it
 * must fail with a message: an offer that waits and goes out later, unseen, would surprise the buyer.
 *
 * @param offerId the offer to change, or undefined for a new one
 */
export function useSaveOffer(listingId: number, offerId?: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (offer: OfferInput) =>
      offerId === undefined
        ? api.post<Offer>(`/api/marketplace/listings/${String(listingId)}/offers`, offer)
        : api.put<Offer>(`/api/marketplace/offers/${String(offerId)}`, offer),
    networkMode: 'always',
    onError: (error) => {
      // Less may be left than the card shows
      if (error instanceof ApiError && error.code === 'CONFLICT') {
        void queryClient.invalidateQueries({ queryKey: listingKeys.all })
      }
    },
    onSettled: () => void queryClient.invalidateQueries({ queryKey: offerKeys.all }),
  })
}

/** Takes back an open offer (ATC-064). It must not go out later either. */
export function useWithdrawOffer(offerId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => api.post<Offer>(`/api/marketplace/offers/${String(offerId)}/withdraw`),
    networkMode: 'always',
    onSettled: () => void queryClient.invalidateQueries({ queryKey: offerKeys.all }),
  })
}
