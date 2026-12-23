package lk.agritech.connect.marketplace.internal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Which listings a buyer wants to see (ATC-058). Every part is optional: {@code null}
 * means "do not filter on this".
 *
 * @param cropId only this crop
 * @param districtId only from this district
 * @param grade only this quality grade, by its code
 * @param kind only harvested or only planned produce
 * @param minKg only listings with at least this many kilograms left. Produce that is not
 * sold by weight cannot be compared, so it is left out.
 * @param readyBy only produce that is ready on or before this date
 */
public record ListingFilter(Integer cropId, Integer districtId, String grade, ListingKind kind, BigDecimal minKg,
		LocalDate readyBy) {

}
