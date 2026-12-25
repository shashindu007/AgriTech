package lk.agritech.connect.marketplace.internal.domain;

/** How the produce gets to the buyer (ATC-055; ER diagram). */
public enum DeliveryOption {

	/** The buyer collects it. */
	PICKUP,

	/** The farmer brings it. */
	DELIVERY,

	/** Both are possible. */
	BOTH

}
