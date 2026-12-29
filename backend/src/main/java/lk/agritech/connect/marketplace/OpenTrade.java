package lk.agritech.connect.marketplace;

import java.math.BigDecimal;

/**
 * What is open in the marketplace now (ATC-096).
 *
 * @param listings that buyers can see
 * @param orders that are agreed, but not completed or cancelled yet
 * @param agreedValue what both sides agreed for these orders, in rupees. Nothing of it is
 * a completed sale.
 */
public record OpenTrade(long listings, long orders, BigDecimal agreedValue) {

}
