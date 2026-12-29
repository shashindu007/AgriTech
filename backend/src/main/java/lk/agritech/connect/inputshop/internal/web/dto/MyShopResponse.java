package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The shop of the signed-in dealer (ATC-077). Farmers see it when both parts are there.")
public record MyShopResponse(@Schema(nullable = true,
		description = "Null while an administrator still has to approve the business.") BusinessResponse business,
		@Schema(nullable = true, description = "Null until the dealer saves it.") ShopDetails shop) {

}
