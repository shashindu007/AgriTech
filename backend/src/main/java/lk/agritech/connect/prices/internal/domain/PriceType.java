package lk.agritech.connect.prices.internal.domain;

/**
 * The kind of market a reference price was reported for. Same values as the
 * {@code market_prices.price_type} check in the database.
 */
public enum PriceType {

	/** Price paid between traders at a wholesale market or economic centre. */
	WHOLESALE,

	/** Price paid by shoppers at a retail market. */
	RETAIL,

	/** Price paid to the farmer at the farm gate. */
	PRODUCER

}
