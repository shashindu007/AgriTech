package lk.agritech.connect.marketplace.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.marketplace.internal.service.OfferService;
import lk.agritech.connect.marketplace.internal.web.dto.ChangeOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.CreateOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.OfferResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The offers of a buyer (ATC-063, ATC-064). Only buyers may call it. */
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
		return this.service.submit(id, userId(user), request);
	}

	@GetMapping("/listings/{id}/offers/mine")
	@Operation(summary = "My open offer on a listing",
			description = "A list with one offer, or an empty one when I have no open offer on it.")
	List<OfferResponse> findOpen(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.findOpen(id, userId(user));
	}

	@PutMapping("/offers/{id}")
	@Operation(summary = "Change my open offer",
			description = "The earlier version is kept for the record. 404 when it is not mine or the listing is not for "
					+ "sale; 409 CONFLICT when less than this quantity is left, OFFER_CHANGED when it was changed "
					+ "after I opened it, OFFER_CLOSED when it is accepted, rejected, withdrawn or over.")
	OfferResponse change(@PathVariable long id, @Valid @RequestBody ChangeOfferRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.change(id, userId(user), request);
	}

	@PostMapping("/offers/{id}/withdraw")
	@Operation(summary = "Withdraw my open offer",
			description = "The farmer cannot accept it any more. 404 when it is not mine; 409 OFFER_CLOSED when it is "
					+ "accepted, rejected, withdrawn or over.")
	OfferResponse withdraw(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.withdraw(id, userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
