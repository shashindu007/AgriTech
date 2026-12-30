package lk.agritech.connect.inputshop.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.accounts.SharedContact;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;

/** One received order with what the dealer needs to handle it (ATC-083). */
@Schema(description = "One order or enquiry I received.")
public record ReceivedOrderDetailsResponse(ReceivedOrderResponse order,
		@Schema(description = "Only what the farmer shares. Every part can be null.") SharedContact farmer,
		@Schema(description = "What I can choose now, the normal next step first. "
				+ "Empty when it is completed or cancelled.") List<InputOrderStatus> nextStatuses) {

}
