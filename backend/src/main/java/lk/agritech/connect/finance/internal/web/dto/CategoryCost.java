package lk.agritech.connect.finance.internal.web.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.finance.internal.domain.CostCategory;

/** The money spent on one kind of cost (ATC-026). */
@Schema(description = "The money spent on one kind of cost.")
public record CategoryCost(CostCategory category, @Schema(description = "In rupees.") BigDecimal amountLkr) {

}
