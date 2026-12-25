package lk.agritech.connect.prices.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;

/** A price import that did not save every row (ATC-094). */
public record PriceImportProblemResponse(long id, String sourceName, LocalDate reportDate, ImportMethod method,
		@Schema(description = "PARTIAL or FAILED.") ImportStatus status, int rowsImported, int rowsRejected,
		@Schema(nullable = true) Instant finishedAt,
		@Schema(description = "The first 20 problems, in simple English. The last line can say how many "
				+ "more there are.") List<String> errors) {

}
