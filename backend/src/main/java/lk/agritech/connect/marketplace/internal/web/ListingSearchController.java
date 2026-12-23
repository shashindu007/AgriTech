package lk.agritech.connect.marketplace.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.marketplace.internal.service.ListingSearchService;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSearchResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The produce search (ATC-057). Buyers use it, and farmers and administrators can see
 * what buyers see.
 */
@RestController
@RequestMapping("/api/marketplace/listings")
@Tag(name = "marketplace")
@PreAuthorize("hasAnyRole('BUYER', 'FARMER', 'ADMIN')")
class ListingSearchController {

	private final ListingSearchService service;

	ListingSearchController(ListingSearchService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Search active listings by crop and variety",
			description = "Exact matches first, then the newest. An English word may have a small typing mistake.")
	ListingSearchResponse search(
			@Parameter(description = "Words from a crop or variety name in English, Sinhala or Tamil. Every word "
					+ "must match. Empty: all active listings.") @RequestParam(required = false) @Size(max = 100,
							message = "Keep the search to 100 characters or fewer.") String q,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.search(q, page, size);
	}

}
