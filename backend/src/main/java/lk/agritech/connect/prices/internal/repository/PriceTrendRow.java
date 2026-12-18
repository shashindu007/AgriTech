package lk.agritech.connect.prices.internal.repository;

import java.math.BigDecimal;
import java.time.LocalDate;

import lk.agritech.connect.prices.internal.domain.UpdateFrequency;

/**
 * One reported price for the trend chart (ATC-049), with the names that tell one line of
 * the chart from another: variety, unit and source. Read only.
 * <p>
 * {@code varietyName}, the Sinhala and Tamil unit names, the three prices and
 * {@code sourceUpdateFrequency} may be {@code null}.
 */
public record PriceTrendRow(LocalDate reportDate, String varietyName, String unitCode, String unitNameEn,
		String unitNameSi, String unitNameTa, String sourceCode, String sourceName,
		UpdateFrequency sourceUpdateFrequency, BigDecimal priceMinLkr, BigDecimal priceMaxLkr, BigDecimal priceAvgLkr) {

}
