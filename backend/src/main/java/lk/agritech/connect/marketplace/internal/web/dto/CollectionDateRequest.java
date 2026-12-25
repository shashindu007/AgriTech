package lk.agritech.connect.marketplace.internal.web.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/**
 * The farmer suggests a collection date, or the buyer confirms the one they see
 * (ATC-070).
 */
public record CollectionDateRequest(@NotNull(message = "Choose the collection date.") LocalDate collectionDate) {

}
