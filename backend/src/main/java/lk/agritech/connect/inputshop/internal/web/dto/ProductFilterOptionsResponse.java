package lk.agritech.connect.inputshop.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the filters of the product search can offer (ATC-080): only what has a product
 * farmers can see, so choosing one filter never gives an empty list.
 */
@Schema(description = "Categories, crops and districts of the products farmers can see.")
public record ProductFilterOptionsResponse(
		@Schema(description = "In their fixed order.") List<ProductChoice> categories,
		@Schema(description = "Crops an administrator checked for a product, by English name.") List<ProductChoice> crops,
		@Schema(description = "Districts of the dealers, in their fixed order.") List<ProductChoice> districts) {

	/** A category, crop or district. The Sinhala and Tamil names may be null. */
	public record ProductChoice(int id, String nameEn, @Schema(nullable = true) String nameSi,
			@Schema(nullable = true) String nameTa) {

	}

}
