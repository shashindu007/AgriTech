package lk.agritech.connect.inputshop.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Everything a farmer sees about one product (ATC-081). */
@Schema(description = "An approved product with all its photos and the shop that sells it.")
public record ProductDetailsResponse(FoundProductResponse product,
		@Schema(description = "Links to all photos, the first one shown first. "
				+ "They work for a few minutes.") List<String> photoUrls,
		@Schema(nullable = true,
				description = "The address and phone number of the shop. Null when the dealer has not saved a "
						+ "shop.") ShopDetails shop) {

}
