package lk.agritech.connect.prices.internal.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.prices.internal.domain.PriceFilter;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.service.ReferencePriceService;
import lk.agritech.connect.prices.internal.web.dto.PriceFilterOptionsResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceListResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reference price list for farmers and buyers (ATC-047), with filters (ATC-048).
 * Administrators can see it too, because they manage the price data (ATC-051).
 */
@RestController
@RequestMapping("/api/prices/market-prices")
@Tag(name = "prices")
class MarketPriceController {

	private final ReferencePriceService service;

	MarketPriceController(ReferencePriceService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize("hasAnyRole('FARMER', 'BUYER', 'ADMIN')")
	@Operation(summary = "List reference prices (newest report first)",
			description = "Reference prices from verified market reports. They are not offers and not live prices: "
					+ "show each one with its source and report date. Every filter is optional.")
	PriceListResponse list(
			@Parameter(description = "Only this crop.") @RequestParam(required = false) @Positive(
					message = "Choose a crop from the list.") Integer cropId,
			@Parameter(description = "Only this market.") @RequestParam(required = false) @Positive(
					message = "Choose a market from the list.") Integer marketId,
			@Parameter(description = "Only this price type.") @RequestParam(required = false) PriceType priceType,
			@Parameter(description = "Only reports on or after this date, for example 2026-11-01.") @RequestParam(
					required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(description = "Only reports on or before this date, for example 2026-11-25.") @RequestParam(
					required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(new PriceFilter(cropId, marketId, priceType, from, to), page, size);
	}

	@GetMapping("/filter-options")
	@PreAuthorize("hasAnyRole('FARMER', 'BUYER', 'ADMIN')")
	@Operation(summary = "Crops and markets to filter reference prices by",
			description = "Only crops and markets that have at least one reference price.")
	PriceFilterOptionsResponse filterOptions() {
		return this.service.filterOptions();
	}

}
