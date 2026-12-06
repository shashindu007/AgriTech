package lk.agritech.connect.prices.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.prices.internal.service.PriceCorrectionService;
import lk.agritech.connect.prices.internal.service.PriceEntryService;
import lk.agritech.connect.prices.internal.web.dto.CorrectPriceRequest;
import lk.agritech.connect.prices.internal.web.dto.CreatePriceRequest;
import lk.agritech.connect.prices.internal.web.dto.MarketPriceResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceFormOptionsResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin entry of one reference price from a verified report (ATC-051), for a price that
 * is not worth a file, and the lists its form offers. Only administrators may add prices.
 */
@RestController
@RequestMapping("/api/admin/prices")
@Tag(name = "prices")
class AdminMarketPriceController {

	private final PriceEntryService service;

	private final PriceCorrectionService corrections;

	AdminMarketPriceController(PriceEntryService service, PriceCorrectionService corrections) {
		this.service = service;
		this.corrections = corrections;
	}

	@PostMapping("/market-prices")
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(summary = "Add one reference price from a verified report",
			description = "The same checks as one row of a price file. Crop and market are names from the lists, "
					+ "unit is a code such as KG, prices are rupees above 0 and at least one is needed. A field that "
					+ "breaks a rule is a 400 VALIDATION_FAILED with the field in errors; a price already saved for "
					+ "the same source and report date is a 409.")
	MarketPriceResponse create(@Valid @RequestBody CreatePriceRequest request, @AuthenticationPrincipal Jwt admin) {
		// The subject of our access tokens is the user ID (AccessTokenIssuer)
		return this.service.addPrice(request, Long.valueOf(admin.getSubject()));
	}

	@PatchMapping("/market-prices/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(summary = "Correct a saved reference price",
			description = "Only the unit and the prices can be corrected, with the same checks as a price file, and "
					+ "a reason is needed. Every correction is recorded for the audit history. 404 when there is no "
					+ "such price; 400 VALIDATION_FAILED when a value breaks a rule or nothing changed.")
	MarketPriceResponse correct(@PathVariable long id, @Valid @RequestBody CorrectPriceRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.corrections.correct(id, request, Long.parseLong(admin.getSubject()));
	}

	@GetMapping("/form-options")
	@PreAuthorize("hasRole('ADMIN')")
	@Operation(summary = "Sources, crops, markets and units for the admin price form",
			description = "Every one of them, also those without prices yet. Area units are left out.")
	PriceFormOptionsResponse formOptions() {
		return this.service.formOptions();
	}

}
