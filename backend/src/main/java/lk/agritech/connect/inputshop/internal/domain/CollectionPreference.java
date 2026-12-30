package lk.agritech.connect.inputshop.internal.domain;

/** How the farmer would like to get the supplies of an order (ATC-082). */
public enum CollectionPreference {

	/** The farmer collects them from the shop. */
	PICKUP,

	/** The farmer asks for a delivery. The dealer decides if that is possible. */
	DELIVERY

}
