package lk.agritech.connect.prices.internal.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.service.PriceTrendService;
import lk.agritech.connect.prices.internal.web.dto.PriceTrendResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Price trend chart (ATC-049): the history of one crop, market and price type. The same
 * people as the price list can see it.
 */
@RestController
@RequestMapping("/api/prices/market-prices/trend")
@Tag(name = "prices")
class PriceTrendController {

	private final PriceTrendService service;

	PriceTrendController(PriceTrendService service) {
		this.service = service;
	}

	// Crop, market and price type are checked with @NotNull instead of "required", so a
	// missing one gets the same clear VALIDATION_FAILED answer as a wrong one.
	@GetMapping
	@PreAuthorize("hasAnyRole('FARMER', 'BUYER', 'ADMIN')")
	@Operation(summary = "Reference price history of one crop, market and price type",
			description = "One line per variety, unit and source. Draw a line only when enoughHistory is true, "
					+ "and break it where afterGap is true: missing periods are never filled in. Without 'from', "
					+ "the last 180 days up to the newest report; never more than 366 days.")
	PriceTrendResponse trend(
			@Parameter(description = "The crop.", required = true) @RequestParam(required = false) @NotNull(
					message = "Choose a crop.") @Positive(message = "Choose a crop from the list.") Integer cropId,
			@Parameter(description = "The market.", required = true) @RequestParam(required = false) @NotNull(
					message = "Choose a market.") @Positive(
							message = "Choose a market from the list.") Integer marketId,
			@Parameter(description = "The price type.", required = true) @RequestParam(required = false) @NotNull(
					message = "Choose a price type.") PriceType priceType,
			@Parameter(description = "Only reports on or after this date, for example 2026-06-01.") @RequestParam(
					required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@Parameter(description = "Only reports on or before this date, for example 2026-11-25.") @RequestParam(
					required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
		return this.service.trend(cropId, marketId, priceType, from, to);
	}

}
