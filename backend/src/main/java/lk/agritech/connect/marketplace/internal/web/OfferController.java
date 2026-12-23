package lk.agritech.connect.marketplace.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.marketplace.internal.service.OfferService;
import lk.agritech.connect.marketplace.internal.web.dto.CreateOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.OfferResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The offers of a buyer (ATC-063). Only buyers may call it. */
@RestController
@RequestMapping("/api/marketplace")
@Tag(name = "marketplace")
@PreAuthorize("hasRole('BUYER')")
class OfferController {

	private final OfferService service;

	OfferController(OfferService service) {
		this.service = service;
	}

	@PostMapping("/listings/{id}/offers")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Send an offer on a listing",
			description = "The quantity is in the unit of the listing. 404 when the listing is not for sale; 409 "
					+ "CONFLICT when less than this quantity is left, OFFER_EXISTS when I already have an open offer "
					+ "on it, OWN_LISTING when it is mine.")
	OfferResponse submit(@PathVariable long id, @Valid @RequestBody CreateOfferRequest request,
			@AuthenticationPrincipal Jwt user) {
		// The subject of our access tokens is the user ID (AccessTokenIssuer)
		return this.service.submit(id, Long.parseLong(user.getSubject()), request);
	}

}
