package lk.agritech.connect.marketplace.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.marketplace.internal.domain.OrderStatus;
import lk.agritech.connect.marketplace.internal.service.OrderService;
import lk.agritech.connect.marketplace.internal.web.dto.CancelOrderRequest;
import lk.agritech.connect.marketplace.internal.web.dto.CollectionDateRequest;
import lk.agritech.connect.marketplace.internal.web.dto.FinalQuantityRequest;
import lk.agritech.connect.marketplace.internal.web.dto.MyOrdersResponse;
import lk.agritech.connect.marketplace.internal.web.dto.OrderDetailsResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The orders of the signed-in farmer or buyer (ATC-070, ATC-071, ATC-074). Everybody sees
 * only their own.
 */
@RestController
@RequestMapping("/api/marketplace/orders")
@Tag(name = "marketplace")
@PreAuthorize("hasAnyRole('FARMER', 'BUYER')")
class OrderController {

	private final OrderService service;

	OrderController(OrderService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "My orders, the newest first",
			description = "Both what I sell and what I buy. Without a status, all of them. The counts are for all my "
					+ "orders.")
	MyOrdersResponse findMine(@RequestParam(required = false) OrderStatus status,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, @AuthenticationPrincipal Jwt user) {
		return this.service.findMine(userId(user), status, page, size);
	}

	@GetMapping("/{id}")
	@Operation(summary = "One of my orders, with its history",
			description = "It does not say who the other side is. 404 when the order is not mine.")
	OrderDetailsResponse find(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.find(id, userId(user));
	}

	@PutMapping("/{id}/collection-date")
	@Operation(summary = "Suggest a collection date",
			description = "Only the farmer, also again until the buyer confirms. The status becomes "
					+ "AWAITING_CONFIRMATION. 403 for the buyer; 404 when the order is not mine; 409 ORDER_CHANGED "
					+ "when it is not possible any more.")
	OrderDetailsResponse suggestDate(@PathVariable long id, @Valid @RequestBody CollectionDateRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.suggestDate(id, userId(user), request.collectionDate());
	}

	@PostMapping("/{id}/confirm-date")
	@Operation(summary = "Confirm the collection date",
			description = "Only the buyer, with the date they see. The status becomes READY_FOR_COLLECTION. 403 for "
					+ "the farmer; 404 when the order is not mine; 409 ORDER_CHANGED when the farmer changed the date "
					+ "or it is not possible any more, CONFLICT when the date is over.")
	OrderDetailsResponse confirmDate(@PathVariable long id, @Valid @RequestBody CollectionDateRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.confirmDate(id, userId(user), request.collectionDate());
	}

	@PutMapping("/{id}/final-quantity")
	@Operation(summary = "Enter the final quantity",
			description = "The farmer or the buyer, when the order is READY_FOR_COLLECTION, also again until the "
					+ "other side confirms. At most the agreed quantity. 404 when the order is not mine; 409 "
					+ "ORDER_CHANGED when it is not possible in the current status.")
	OrderDetailsResponse suggestQuantity(@PathVariable long id, @Valid @RequestBody FinalQuantityRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.suggestQuantity(id, userId(user), request.finalQuantity());
	}

	@PostMapping("/{id}/complete")
	@Operation(summary = "Confirm the final quantity and complete the order",
			description = "Only the side that did not enter it, with the quantity they see. The total is calculated "
					+ "again, and the order is locked. 403 for my own quantity; 404 when the order is not mine; 409 "
					+ "ORDER_CHANGED when the quantity was changed or it is not possible in the current status.")
	OrderDetailsResponse complete(@PathVariable long id, @Valid @RequestBody FinalQuantityRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.complete(id, userId(user), request.finalQuantity());
	}

	@PostMapping("/{id}/cancel")
	@Operation(summary = "Cancel an order",
			description = "The farmer or the buyer, with a reason, until the order is COMPLETED. The agreed quantity "
					+ "goes back to the listing. 404 when the order is not mine; 409 ORDER_CHANGED when it is already "
					+ "completed or cancelled.")
	OrderDetailsResponse cancel(@PathVariable long id, @Valid @RequestBody CancelOrderRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.cancel(id, userId(user), request.reason());
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
