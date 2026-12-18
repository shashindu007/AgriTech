package lk.agritech.connect.prices.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Everything the admin price form can offer (ATC-051): every source, crop, market and
 * price unit, also those without prices yet. The form sends back the English crop name,
 * the market name and the unit code, as a price file does.
 *
 * @param sources price sources, in their fixed order
 * @param crops crops by English name, each with its varieties
 * @param markets markets by name
 * @param units units a price can be given in (no area units)
 */
public record PriceFormOptionsResponse(List<Source> sources, List<Crop> crops, List<MarketPriceResponse.Market> markets,
		List<Unit> units) {

	/** A price source, for example HARTI. */
	@Schema(name = "PriceFormSource")
	public record Source(String code, String name) {

	}

	/** A crop and the names of its varieties, by name. */
	@Schema(name = "PriceFormCrop")
	public record Crop(int id, String nameEn, @Schema(nullable = true) String nameSi,
			@Schema(nullable = true) String nameTa, List<String> varieties) {

	}

	/** A unit, for example KG. */
	@Schema(name = "PriceFormUnit")
	public record Unit(String code, String nameEn, String nameSi, @Schema(nullable = true) String nameTa) {

	}

}
