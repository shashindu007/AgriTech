package lk.agritech.connect.inputshop.internal.domain;

import java.math.BigDecimal;

/**
 * A farmer sent an order or enquiry to a dealer (ATC-082). It is published inside the
 * transaction that saves it, so whatever listens is saved with it or not at all.
 *
 * @param productName the product it is about
 * @param quantity packages; null for an enquiry
 * @param total rupees for everything; null for an enquiry
 */
public record InputOrderPlaced(InputOrder order, long productId, String productName, Integer quantity,
		BigDecimal total) {

}
