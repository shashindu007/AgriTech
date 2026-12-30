package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** An order or enquiry the signed-in farmer sent (ATC-082). */
@Schema(description = "An order or enquiry I sent to a dealer.")
public record PlacedOrderResponse(ReceivedOrderResponse order, OrderDealer dealer) {

	/** Who received it. */
	@Schema(description = "The dealer I sent it to.")
	public record OrderDealer(@Schema(description = "The ID of the shop.") long id,
			@Schema(nullable = true,
					description = "Null when the dealer is not on the website now.") String businessName,
			@Schema(description = "Whether the shop page can be opened.") boolean hasShop) {

	}

}
