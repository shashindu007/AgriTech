package lk.agritech.connect.inputshop.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.inputshop.internal.service.PlacedOrderService;
import lk.agritech.connect.inputshop.internal.web.dto.PlaceOrderRequest;
import lk.agritech.connect.inputshop.internal.web.dto.PlacedOrderResponse;
import lk.agritech.connect.inputshop.internal.web.dto.PlacedOrdersResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The orders and enquiries a farmer sends to dealers (ATC-082). Every farmer sees only
 * their own.
 */
@RestController
@RequestMapping("/api/inputshop/orders")
@Tag(name = "inputshop")
@PreAuthorize("hasRole('FARMER')")
class PlacedOrderController {

	private final PlacedOrderService service;

	PlacedOrderController(PlacedOrderService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Order a product, or ask the dealer about it",
			description = "The dealer is told. An order needs quantity, seenPriceLkr and collection; an enquiry needs a "
					+ "message. 404 when the product cannot be seen; 409 CONFLICT when there are fewer packages in "
					+ "stock, PRICE_CHANGED when the price is a new one, OWN_LISTING when it is my own product.")
	PlacedOrderResponse placeOrder(@Valid @RequestBody PlaceOrderRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.place(userId(user), request);
	}

	@GetMapping("/mine")
	@Operation(summary = "Orders and enquiries I sent", description = "The newest first.")
	PlacedOrdersResponse findMyOrders(@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, @AuthenticationPrincipal Jwt user) {
		return this.service.findMine(userId(user), page, size);
	}

	@GetMapping("/mine/{id}")
	@Operation(summary = "One order or enquiry I sent", description = "404 when it is not mine.")
	PlacedOrderResponse findMyOrder(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.find(id, userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
