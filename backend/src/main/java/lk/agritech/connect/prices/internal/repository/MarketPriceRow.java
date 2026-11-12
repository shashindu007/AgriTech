package lk.agritech.connect.prices.internal.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

/**
 * One row of the reference price list, already joined with the crop, market, unit and
 * source names. Read only.
 * <p>
 * Fields that may be empty in the database are {@code null} here: {@code varietyName},
 * the Sinhala and Tamil names, the three prices and {@code sourceUpdateFrequency}.
 */
public record MarketPriceRow(long id, int cropId, String cropNameEn, String cropNameSi, String cropNameTa,
		String varietyName, int marketId, String marketName, short districtId, PriceType priceType, String unitCode,
		String unitNameEn, String unitNameSi, String unitNameTa, BigDecimal priceMinLkr, BigDecimal priceMaxLkr,
		BigDecimal priceAvgLkr, LocalDate reportDate, String sourceCode, String sourceName,
		UpdateFrequency sourceUpdateFrequency, Instant updatedAt) {

}
