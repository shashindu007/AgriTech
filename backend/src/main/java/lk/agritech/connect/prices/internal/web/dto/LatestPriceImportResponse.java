package lk.agritech.connect.prices.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

/**
 * The newest report of one price source, for the data status page (ATC-094).
 *
 * @param pricesSaved the prices of all uploads and entries for that report together, so
 * one typed price does not look like a full report
 */
public record LatestPriceImportResponse(String sourceCode, String sourceName,
		@Schema(nullable = true, description = "How often the source publishes.") UpdateFrequency updateFrequency,
		@Schema(nullable = true, description = "Empty when no price was saved yet.") LocalDate reportDate,
		long pricesSaved,
		@Schema(nullable = true, description = "When the last price of that report was saved.") Instant savedAt) {

}
