// Changes to the signed-in farmer's listings (ATC-054, ATC-056), a buyer's offers (ATC-063, ATC-064),
// the farmer's answers to them (ATC-066), the collection date (ATC-070) and the
// final quantity (ATC-071) of an order.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError, api } from '../../../api/client'
import type { components } from '../../../api/generated/schema'
import {
  listingKeys,
  offerKeys,
  orderKeys,
  useReloadListings,
  type Listing,
  type Offer,
  type OrderDetails,
  type ReceivedOffer,
  type ReceivedOffers,
} from './queries'

export type { Offer }

export type NewListing = components['schemas']['CreateListingRequest']
export type ListingChange = components['schemas']['UpdateListingRequest']
export type OfferInput = components['schemas']['CreateOfferRequest']
type OfferChange = components['schemas']['ChangeOfferRequest']
type AnswerInput = components['schemas']['AnswerOfferRequest']
type AnsweredOffer = components['schemas']['AnsweredOfferResponse']
type CollectionDateInput = components['schemas']['CollectionDateRequest']
type CancelOrderInput = components['schemas']['CancelOrderRequest']
type FinalQuantityInput = components['schemas']['FinalQuantityRequest']
export type OfferAnswer = 'accept' | 'reject'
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
 * @param offer the offer to change, or undefined for a new one. The server refuses the change when it
 *   has a newer version than this one.
 */
export function useSaveOffer(listingId: number, offer?: Offer) {
  const queryClient = useQueryClient()
  const reloadListings = useReloadListings()
  return useMutation({
    mutationFn: (values: OfferInput) => {
      if (!offer) {
        return api.post<Offer>(`/api/marketplace/listings/${String(listingId)}/offers`, values)
      }
      const change: OfferChange = { ...values, revisionNo: offer.revisionNo ?? 0 }
      return api.put<Offer>(`/api/marketplace/offers/${String(offer.id)}`, change)
    },
    networkMode: 'always',
    onError: (error) => {
      // Less may be left than the card shows, or the farmer changed the smallest quantity. After a 404
      // the form does it when it closes: the listing leaves the list, and the message with it.
      if (error instanceof ApiError && (error.status === 400 || error.code === 'CONFLICT')) {
        void reloadListings()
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

/**
 * Accepts or rejects a buyer's offer (ATC-066). It must not go out later, unseen: the farmer may have
 * sold the produce to somebody else by then.
 *
 * @param offer as the farmer saw it. The server refuses the answer when the buyer changed it since.
 */
export function useAnswerOffer(listingId: number, offer: ReceivedOffer) {
  const queryClient = useQueryClient()
  /** Takes the offer off the screen at once, before the list is loaded again */
  const removeOffer = () =>
    queryClient.setQueryData<ReceivedOffers>(
      offerKeys.received(listingId),
      (received) =>
        received && { ...received, offers: received.offers?.filter(({ id }) => id !== offer.id) },
    )
  return useMutation({
    mutationFn: (answer: OfferAnswer) => {
      const seen: AnswerInput = { revisionNo: offer.revisionNo ?? 0 }
      return api.post<AnsweredOffer>(`/api/marketplace/offers/${String(offer.id)}/${answer}`, seen)
    },
    networkMode: 'always',
    onSuccess: removeOffer,
    onError: (error) => {
      if (error instanceof ApiError && error.code === 'OFFER_CLOSED') removeOffer()
    },
    // Also after an error: the offer or what is left may have changed. A sale changes the listing too
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: offerKeys.all })
      void queryClient.invalidateQueries({ queryKey: listingKeys.all })
      void queryClient.invalidateQueries({ queryKey: orderKeys.all })
    },
  })
}

/**
 * After a step in an order: the server's answer is the new order, so only the lists are loaded again.
 * After an error everything is, because the other side may have changed the order.
 */
function useOrderResult(orderId: number) {
  const queryClient = useQueryClient()
  const queryKey = orderKeys.details(orderId)
  return {
    onSuccess: async (details: OrderDetails) => {
      // An older answer that is still on its way must not replace the new order
      await queryClient.cancelQueries({ queryKey })
      queryClient.setQueryData(queryKey, details)
      void queryClient.invalidateQueries({ queryKey: orderKeys.lists })
    },
    onError: () => void queryClient.invalidateQueries({ queryKey: orderKeys.all }),
  }
}

type DateStep = CollectionDateInput & { step: 'suggest' | 'confirm' }

/**
 * The farmer suggests a collection date, or the buyer confirms the one on the screen (ATC-070). The
 * server refuses the confirmation when the farmer changed the date since. It must not go out later.
 */
export function useAgreeOnDate(orderId: number) {
  const result = useOrderResult(orderId)
  return useMutation({
    mutationFn: ({ step, collectionDate }: DateStep) => {
      const address = `/api/marketplace/orders/${String(orderId)}`
      const input: CollectionDateInput = { collectionDate }
      return step === 'suggest'
        ? api.put<OrderDetails>(`${address}/collection-date`, input)
        : api.post<OrderDetails>(`${address}/confirm-date`, input)
    },
    networkMode: 'always',
    ...result,
  })
}

type QuantityStep = FinalQuantityInput & { step: 'suggest' | 'confirm' }

/**
 * One side enters the final quantity, or the other side confirms the one on the screen, and the order
 * is completed (ATC-071). The server refuses the confirmation when the quantity was changed since. It
 * must not go out later.
 */
export function useAgreeOnQuantity(orderId: number) {
  const result = useOrderResult(orderId)
  return useMutation({
    mutationFn: ({ step, finalQuantity }: QuantityStep) => {
      const address = `/api/marketplace/orders/${String(orderId)}`
      const input: FinalQuantityInput = { finalQuantity }
      return step === 'suggest'
        ? api.put<OrderDetails>(`${address}/final-quantity`, input)
        : api.post<OrderDetails>(`${address}/complete`, input)
    },
    networkMode: 'always',
    ...result,
  })
}

/**
 * The farmer or the buyer cancels their order (ATC-074). The quantity goes back to the listing, so the
 * listings are loaded again too. It must not go out later.
 */
export function useCancelOrder(orderId: number) {
  const queryClient = useQueryClient()
  const result = useOrderResult(orderId)
  return useMutation({
    mutationFn: (input: CancelOrderInput) =>
      api.post<OrderDetails>(`/api/marketplace/orders/${String(orderId)}/cancel`, input),
    networkMode: 'always',
    ...result,
    onSuccess: async (details) => {
      void queryClient.invalidateQueries({ queryKey: listingKeys.all })
      await result.onSuccess(details)
    },
  })
}
