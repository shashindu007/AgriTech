package lk.agritech.connect.marketplace;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * An offer and the order it became, as they are now (ATC-075).
 *
 * @param offerStatus for example {@code ACCEPTED}
 * @param orderId null when the offer was not accepted
 * @param orderStatus for example {@code COMPLETED}, or null without an order
 * @param unit the unit of every quantity of the offer and the order
 */
public record Trade(long offerId, String offerStatus, Long orderId, String orderStatus, long listingId, long farmerId,
		long buyerId, TranslatedNames crop, TranslatedNames unit) {

	/** The table names of the offer and the order in the audit history. */
	public static final String OFFERS = "offers";

	public static final String ORDERS = "orders";

}
