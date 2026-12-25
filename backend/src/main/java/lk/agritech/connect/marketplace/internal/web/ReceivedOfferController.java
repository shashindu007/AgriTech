package lk.agritech.connect.marketplace.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.marketplace.internal.service.ReceivedOfferService;
import lk.agritech.connect.marketplace.internal.web.dto.ReceivedOffersResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The offers on a farmer's own listings (ATC-065). Only farmers may call it. Buyers use
 * {@link OfferController}.
 */
@RestController
@RequestMapping("/api/marketplace")
@Tag(name = "marketplace")
@PreAuthorize("hasRole('FARMER')")
class ReceivedOfferController {

	private final ReceivedOfferService service;

	ReceivedOfferController(ReceivedOfferService service) {
		this.service = service;
	}

	@GetMapping("/listings/{id}/offers")
	@Operation(summary = "The open offers on my listing",
			description = "With the listing, the highest total first. It does not say who the buyers are. 404 when the "
					+ "listing is not mine.")
	ReceivedOffersResponse findOpen(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		// The subject of our access tokens is the user ID (AccessTokenIssuer)
		return this.service.findOpen(id, Long.parseLong(user.getSubject()));
	}

}
