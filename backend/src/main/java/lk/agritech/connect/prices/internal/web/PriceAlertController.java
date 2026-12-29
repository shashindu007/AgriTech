package lk.agritech.connect.prices.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.prices.internal.service.PriceAlertService;
import lk.agritech.connect.prices.internal.web.dto.ChangePriceAlertRequest;
import lk.agritech.connect.prices.internal.web.dto.CreatePriceAlertRequest;
import lk.agritech.connect.prices.internal.web.dto.PriceAlertResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A farmer's own price alerts (ATC-052). Only farmers may call it; an alert of someone
 * else is a 404.
 */
@RestController
@RequestMapping("/api/prices/alerts")
@Tag(name = "prices")
@PreAuthorize("hasRole('FARMER')")
class PriceAlertController {

	private final PriceAlertService service;

	PriceAlertController(PriceAlertService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List my price alerts", description = "The active ones, then the ones that were reached last.")
	List<PriceAlertResponse> list(@AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a price alert",
			description = "I get one notification when a new report has a reference price that reaches the target. "
					+ "Prices saved before do not count. 409 when I have too many active alerts, or one for the "
					+ "same prices and direction.")
	PriceAlertResponse create(@Valid @RequestBody CreatePriceAlertRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(userId(user), request);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change the target of one of my price alerts",
			description = "Also switches it on when it was reached. 404 when it is not mine; 409 as for a new alert.")
	PriceAlertResponse change(@PathVariable long id, @Valid @RequestBody ChangePriceAlertRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.change(id, userId(user), request);
	}

	@PostMapping("/{id}/reactivate")
	@Operation(summary = "Switch on a price alert that was reached",
			description = "It waits for the next report. A second call changes nothing. 404 when it is not mine; "
					+ "409 as for a new alert.")
	PriceAlertResponse reactivate(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.reactivate(id, userId(user));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Remove one of my price alerts", description = "404 when it is not mine.")
	void remove(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		this.service.remove(id, userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
