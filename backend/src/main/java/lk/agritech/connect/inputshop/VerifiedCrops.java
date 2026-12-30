package lk.agritech.connect.inputshop;

import java.util.List;

/**
 * The crops a product suits, as an administrator checked them (ATC-080).
 *
 * @param cropIds each crop once; empty when nothing was checked
 * @param source where it is written, for example on the label of the product; null
 * without crops
 */
public record VerifiedCrops(List<Integer> cropIds, String source) {

	/** Nothing was checked, so farmers see no crops for the product. */
	public static final VerifiedCrops NONE = new VerifiedCrops(List.of(), null);

	public VerifiedCrops {
		cropIds = List.copyOf(cropIds);
	}

}
