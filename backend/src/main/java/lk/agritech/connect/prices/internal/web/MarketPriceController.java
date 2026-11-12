package lk.agritech.connect.prices.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.prices.internal.service.ReferencePriceService;
import lk.agritech.connect.prices.internal.web.dto.PriceListResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reference price list for farmers and buyers (ATC-047). Administrators can see it too,
 * because they manage the price data (ATC-051).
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
					+ "show each one with its source and report date.")
	PriceListResponse list(@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(page, size);
	}

}
