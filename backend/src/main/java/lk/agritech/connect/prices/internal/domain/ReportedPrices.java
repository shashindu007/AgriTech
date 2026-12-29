package lk.agritech.connect.prices.internal.domain;

import java.math.BigDecimal;

/**
 * The prices one report gives for a crop, in rupees. Not every source gives all three, so
 * each one may be {@code null}.
 */
public record ReportedPrices(BigDecimal min, BigDecimal max, BigDecimal avg) {

}
