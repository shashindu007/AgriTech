package lk.agritech.connect.inputshop.internal.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.inputshop.internal.domain.InputOrderKind;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** An order or enquiry that a farmer sent to the signed-in dealer (ATC-083). */
@Schema(description = "An order or enquiry I received.")
public record ReceivedOrderResponse(long id, InputOrderKind kind,
		@Schema(description = "NEW is shown as received.") InputOrderStatus status,
		@Schema(nullable = true,
				description = "Rupees for everything. Null when an enquiry has no total.") BigDecimal totalLkr,
		@Schema(nullable = true, description = "What the farmer wrote.") String message, Instant createdAt,
		@Schema(description = "Can be empty for an enquiry.") List<InputOrderItem> items) {

	/** One product of the order. */
	public record InputOrderItem(long productId, String name, BigDecimal packageSize, TranslatedNames packageUnit,
			@Schema(description = "How many packages.") int quantity,
			@Schema(description = "Rupees for one package when the farmer ordered. "
					+ "A later price change does not change it.") BigDecimal unitPriceLkr) {

	}

}
