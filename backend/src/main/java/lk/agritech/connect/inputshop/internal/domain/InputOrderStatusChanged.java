package lk.agritech.connect.inputshop.internal.domain;

import java.time.Instant;

/**
 * A dealer changed the status of an order or enquiry (ATC-083). It is published inside
 * the transaction that saves this, so whatever listens is saved with it or not at all.
 *
 * @param before the order with its earlier status
 * @param reason why it was cancelled, or null
 */
public record InputOrderStatusChanged(InputOrder before, InputOrderStatus status, String reason, Instant changedAt) {

}
