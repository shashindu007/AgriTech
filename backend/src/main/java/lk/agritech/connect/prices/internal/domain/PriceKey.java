package lk.agritech.connect.prices.internal.domain;

/**
 * What makes a reference price unique inside one report (one source and one report date),
 * the same as the {@code market_prices_report_uk} key in the database.
 *
 * @param varietyId {@code null} when the report gives no variety
 */
public record PriceKey(int cropId, Integer varietyId, int marketId, PriceType priceType) {

}
