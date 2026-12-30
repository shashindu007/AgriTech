package lk.agritech.connect.inputshop.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.inputshop.internal.domain.InputOrderStatus;
import lk.agritech.connect.inputshop.internal.service.ReceivedOrderService;
import lk.agritech.connect.inputshop.internal.web.dto.ChangeOrderStatusRequest;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrderDetailsResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ReceivedOrdersResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The orders and enquiries a dealer received (ATC-083). Every dealer sees only their own.
 */
@RestController
@RequestMapping("/api/inputshop/orders/received")
@Tag(name = "inputshop")
@PreAuthorize("hasRole('DEALER')")
class ReceivedOrderController {

	private final ReceivedOrderService service;

	ReceivedOrderController(ReceivedOrderService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Orders and enquiries I received, the newest first",
			description = "Without a status, all of them. The counts are for all my orders.")
	ReceivedOrdersResponse findReceivedOrders(@RequestParam(required = false) InputOrderStatus status,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, @AuthenticationPrincipal Jwt user) {
		return this.service.findReceived(userId(user), status, page, size);
	}

	@GetMapping("/{id}")
	@Operation(summary = "One order or enquiry I received",
			description = "With the contact details the farmer shares, and the steps I can take now. 404 when it is "
					+ "not mine.")
	ReceivedOrderDetailsResponse findReceivedOrder(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.find(id, userId(user));
	}

	@PostMapping("/{id}/status")
	@Operation(summary = "Change the status of an order I received",
			description = "Only a status from nextStatuses, and the farmer is told. Cancelling needs a reason. 404 "
					+ "when it is not mine; 409 ORDER_CHANGED when it changed meanwhile or this is not possible now.")
	ReceivedOrderDetailsResponse changeReceivedOrderStatus(@PathVariable long id,
			@Valid @RequestBody ChangeOrderStatusRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.changeStatus(id, userId(user), request.toChange());
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
