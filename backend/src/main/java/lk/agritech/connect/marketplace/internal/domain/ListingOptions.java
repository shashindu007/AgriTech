package lk.agritech.connect.marketplace.internal.domain;

import java.math.BigDecimal;

/**
 * What a farmer may add to a listing (ATC-055). Each one may be null: the farmer did not
 * say.
 *
 * @param askingPricePerUnit rupees for one unit of the listing
 * @param minOrderQuantity the smallest quantity for an offer, in the unit of the listing
 * @param deliveryOption who brings or collects the produce
 */
public record ListingOptions(BigDecimal askingPricePerUnit, BigDecimal minOrderQuantity,
		DeliveryOption deliveryOption) {

}
