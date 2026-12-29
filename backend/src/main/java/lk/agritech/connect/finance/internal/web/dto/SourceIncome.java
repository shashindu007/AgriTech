package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.finance.internal.domain.IncomeSource;

/** The money received from one source (ATC-030). */
@Schema(description = "The money received from one source.")
public record SourceIncome(IncomeSource source, @Schema(description = "In rupees.") BigDecimal amountLkr) {

}
