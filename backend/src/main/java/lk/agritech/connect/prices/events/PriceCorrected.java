package lk.agritech.connect.prices.events;

/**
 * An administrator corrected a saved reference price (ATC-051). It is published inside
 * the transaction that saves the new values.
 */
public record PriceCorrected(long priceId) {

}
