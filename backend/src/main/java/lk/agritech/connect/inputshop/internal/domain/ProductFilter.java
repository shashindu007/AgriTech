package lk.agritech.connect.inputshop.internal.domain;

import java.math.BigDecimal;

/**
 * Which products a farmer wants to see (ATC-080). Every part is optional: {@code null}
 * means "do not filter on this". A product must match all the others.
 *
 * @param categoryId only this category
 * @param cropId only products an administrator checked for this crop
 * @param districtId only from dealers in this district
 * @param minPrice at least this many rupees for one package
 * @param maxPrice at most this many rupees for one package
 * @param inStock {@code true}: leave out what is out of stock
 */
public record ProductFilter(Integer categoryId, Integer cropId, Integer districtId, BigDecimal minPrice,
		BigDecimal maxPrice, boolean inStock) {

}
