package lk.agritech.connect.marketplace.internal.domain;

/**
 * The status of an offer (ER diagram). A new offer is pending until the farmer answers,
 * the buyer withdraws it, or its time is over.
 */
public enum OfferStatus {

	PENDING, ACCEPTED, REJECTED, EXPIRED, WITHDRAWN

}
