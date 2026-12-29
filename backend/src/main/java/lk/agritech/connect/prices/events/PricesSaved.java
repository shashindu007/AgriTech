package lk.agritech.connect.prices.events;

/**
 * New reference prices of one report were saved: an uploaded file or a typed price
 * (ATC-051). It is published once for an import, inside the transaction that saves the
 * prices, and only when there is at least one.
 *
 * @param importId the import the new prices belong to. One file can have thousands of
 * prices, so the event does not list them
 */
public record PricesSaved(long importId) {

}
