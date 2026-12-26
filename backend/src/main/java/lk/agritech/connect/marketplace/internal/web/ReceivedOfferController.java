package lk.agritech.connect.marketplace.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.marketplace.internal.service.AcceptOfferService;
import lk.agritech.connect.marketplace.internal.service.ReceivedOfferService;
import lk.agritech.connect.marketplace.internal.web.dto.AnswerOfferRequest;
import lk.agritech.connect.marketplace.internal.web.dto.AnsweredOfferResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ReceivedOffersResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The offers on a farmer's own listings (ATC-065) and the farmer's answers (ATC-066).
 * Only farmers may call it. Buyers use {@link OfferController}.
 */
@RestController
@RequestMapping("/api/marketplace")
@Tag(name = "marketplace")
@PreAuthorize("hasRole('FARMER')")
class ReceivedOfferController {

	private final ReceivedOfferService service;

	private final AcceptOfferService acceptService;

	ReceivedOfferController(ReceivedOfferService service, AcceptOfferService acceptService) {
		this.service = service;
		this.acceptService = acceptService;
	}

	@GetMapping("/listings/{id}/offers")
	@Operation(summary = "The open offers on my listing",
			description = "With the listing, the highest total first. It does not say who the buyers are, only "
					+ "whether each one is verified. 404 when the listing is not mine.")
	ReceivedOffersResponse findOpen(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.findOpen(id, userId(user));
	}

	@PostMapping("/offers/{id}/accept")
	@Operation(summary = "Accept an offer on my listing",
			description = "Takes the quantity from the listing and makes the order. 404 when the listing is not mine; 409 "
					+ "when the offer is not open any more, the buyer changed it in the meantime, the listing is not "
					+ "for sale, or too little is left.")
	AnsweredOfferResponse accept(@PathVariable long id, @Valid @RequestBody AnswerOfferRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.acceptService.accept(id, userId(user), request.revisionNo());
	}

	@PostMapping("/offers/{id}/reject")
	@Operation(summary = "Reject an offer on my listing",
			description = "404 when the listing is not mine; 409 when the offer is not open any more or the buyer "
					+ "changed it in the meantime.")
	AnsweredOfferResponse reject(@PathVariable long id, @Valid @RequestBody AnswerOfferRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.reject(id, userId(user), request.revisionNo());
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
