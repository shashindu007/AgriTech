package lk.agritech.connect.inputshop;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A product that waits for an administrator (ATC-084). Farmers must not see it yet.
 *
 * @param version send it back with the decision, so nobody decides about details they did
 * not see
 * @param dealerId the user who sells it
 * @param brand may be null
 * @param stockStatus {@code IN_STOCK}, {@code LOW} or {@code OUT}
 * @param waitingSince when the dealer last changed it
 * @param photoIds the files of its photos, the first one shown first
 */
public record ProductToReview(long id, int version, long dealerId, String name, String brand, String description,
		TranslatedNames category, BigDecimal packageSize, TranslatedNames packageUnit, BigDecimal priceLkr,
		int stockQty, String stockStatus, Instant waitingSince, List<Long> photoIds) {

}
