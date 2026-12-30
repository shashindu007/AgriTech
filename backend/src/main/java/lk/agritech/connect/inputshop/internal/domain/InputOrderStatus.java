package lk.agritech.connect.inputshop.internal.domain;

/**
 * Where an order or enquiry to a dealer is now (ATC-083). {@link InputOrderKind} says
 * what can come next.
 */
public enum InputOrderStatus {

	/** The dealer received it and has not answered yet. */
	NEW, CONFIRMED, READY, COMPLETED, CANCELLED

}
