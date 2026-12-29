package lk.agritech.connect.marketplace;

import java.util.Optional;

/**
 * What an administrator may look up about offers and orders (ATC-075). <strong>It does
 * not check who is asking</strong>, so the endpoint that calls it must be for
 * administrators only: buyers and farmers do not know each other's ID.
 */
public interface TradesApi {

	/** The offer with this ID, open or closed, and the order it became. */
	Optional<Trade> findByOffer(long offerId);

	/** The order with this ID and the offer it came from. */
	Optional<Trade> findByOrder(long orderId);

}
