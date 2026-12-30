package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.inputshop.ProductToReview;

/** A waiting product with its dealer (ATC-084). */
public record ProductReviewItemResponse(ProductToReview product, @Schema(nullable = true) String dealerName,
		@Schema(nullable = true,
				description = "Null when the dealer is not verified now. Farmers do not see the product then, "
						+ "also when it is approved.") String businessName,
		@Schema(description = "It is my product. Another administrator has to decide it.") boolean own) {

}
