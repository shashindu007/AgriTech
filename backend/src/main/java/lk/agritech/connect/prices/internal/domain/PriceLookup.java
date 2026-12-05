package lk.agritech.connect.prices.internal.domain;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * What a price file is checked against (ATC-051): the crops, varieties, markets and units
 * that exist, and the prices already saved for the same report. Names and codes are found
 * without caring about upper or lower case.
 *
 * @param crops crop ID by English name, in lower case
 * @param varieties variety ID by name in lower case, for each crop ID
 * @param markets market ID by name, in lower case
 * @param units unit by code and by English name, in lower case
 * @param alreadySaved prices already saved for this source and report date
 */
public record PriceLookup(Map<String, Integer> crops, Map<Integer, Map<String, Integer>> varieties,
		Map<String, Integer> markets, Map<String, Unit> units, Set<PriceKey> alreadySaved) {

	/**
	 * A unit a price can be given in.
	 *
	 * @param kind {@code AREA}, {@code WEIGHT}, {@code VOLUME} or {@code COUNT}
	 */
	public record Unit(short id, String code, String kind) {

		/** A price per acre or perch makes no sense, so area units are not allowed. */
		public boolean usableForPrices() {
			return !"AREA".equals(this.kind);
		}

	}

	/**
	 * The form every name and code is kept in, so "Beans", "beans" and " BEANS" match.
	 */
	public static String normal(String name) {
		return name.strip().toLowerCase(Locale.ROOT);
	}

	public Integer crop(String name) {
		return this.crops.get(normal(name));
	}

	public Integer variety(int cropId, String name) {
		return this.varieties.getOrDefault(cropId, Map.of()).get(normal(name));
	}

	public Integer market(String name) {
		return this.markets.get(normal(name));
	}

	public Unit unit(String codeOrName) {
		return this.units.get(normal(codeOrName));
	}

}
