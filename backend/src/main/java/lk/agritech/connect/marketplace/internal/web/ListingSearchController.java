package lk.agritech.connect.marketplace.internal.web;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.marketplace.internal.domain.ListingFilter;
import lk.agritech.connect.marketplace.internal.domain.ListingKind;
import lk.agritech.connect.marketplace.internal.domain.ListingSort;
import lk.agritech.connect.marketplace.internal.service.ListingSearchService;
import lk.agritech.connect.marketplace.internal.web.dto.FoundListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingFilterOptionsResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSearchResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The produce search (ATC-057, ATC-058) and the details of one listing (ATC-059). Buyers
 * use it, and farmers and administrators can see what buyers see.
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
			description = "Exact matches first, then in the chosen order. An English word may have a small typing "
					+ "mistake. Every filter is optional, and a listing must match all of them.")
	ListingSearchResponse search(
			@Parameter(description = "Words from a crop or variety name in English, Sinhala or Tamil. Every word "
					+ "must match. Empty: all active listings.") @RequestParam(required = false) @Size(max = 100,
							message = "Keep the search to 100 characters or fewer.") String q,
			@Parameter(description = "Only this crop.") @RequestParam(required = false) @Positive(
					message = "Choose a crop from the list.") Integer cropId,
			@Parameter(description = "Only from this district.") @RequestParam(required = false) @Positive(
					message = "Choose a district from the list.") Integer districtId,
			@Parameter(description = "Only this quality grade, for example A.") @RequestParam(
					required = false) @Pattern(regexp = "\\P{Cntrl}{0,10}",
							message = "Choose a grade from the list.") String grade,
			@Parameter(description = "Only harvested or only planned produce.") @RequestParam(
					required = false) ListingKind kind,
			@Parameter(description = "At least this many kilograms left. Produce not sold by weight is left "
					+ "out.") @RequestParam(required = false) @Positive(message = "Enter a quantity above 0.") @Digits(
							integer = 9, fraction = 3, message = "Use at most 3 decimals.") BigDecimal minKg,
			@Parameter(description = "Ready on or before this date, for example 2027-01-15.") @RequestParam(
					required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate readyBy,
			@Parameter(description = "SOONEST: what can be collected first; harvested produce is ready "
					+ "now.") @RequestParam(defaultValue = "NEWEST") ListingSort sort,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		ListingFilter filter = new ListingFilter(cropId, districtId, emptyToNull(grade), kind, minKg, readyBy);
		return this.service.search(q, filter, sort, page, size);
	}

	@GetMapping("/filter-options")
	@Operation(summary = "Crops, districts and grades to filter the active listings by",
			description = "Only the ones that have at least one active listing.")
	ListingFilterOptionsResponse filterOptions() {
		return this.service.filterOptions();
	}

	@GetMapping("/{id}")
	@Operation(summary = "One listing that is for sale now",
			description = "The place is only the district, and it does not say who the farmer is. 404 when the "
					+ "listing is not active or nothing is left, also for its own farmer.")
	FoundListingResponse details(@PathVariable long id) {
		return this.service.details(id);
	}

	/** {@code ?grade=} means no grade was chosen, as for the other filters. */
	private static String emptyToNull(String text) {
		return (text != null && !text.isBlank()) ? text : null;
	}

}
