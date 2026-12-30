package lk.agritech.connect.admin.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.admin.internal.service.ProductReviewQueueService;
import lk.agritech.connect.admin.internal.web.dto.ApproveProductRequest;
import lk.agritech.connect.admin.internal.web.dto.ProductReviewPageResponse;
import lk.agritech.connect.admin.internal.web.dto.RejectProductRequest;
import lk.agritech.connect.inputshop.ProductReviewApi;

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
 * Administrators review the products of dealers before farmers see them (ATC-084). Only
 * they may call these: the inputshop module does not check who is asking.
 */
@RestController
@RequestMapping("/api/admin/products")
@Tag(name = "admin")
@PreAuthorize("hasRole('ADMIN')")
class ProductReviewController {

	private final ProductReviewQueueService queue;

	private final ProductReviewApi products;

	ProductReviewController(ProductReviewQueueService queue, ProductReviewApi products) {
		this.queue = queue;
		this.products = products;
	}

	@GetMapping
	@Operation(summary = "Dealer products that wait for a review",
			description = "10 per page, the longest waiting first.")
	ProductReviewPageResponse waiting(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
			@AuthenticationPrincipal Jwt user) {
		return this.queue.find(page, userId(user));
	}

	@PostMapping("/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Approve a dealer product",
			description = "Farmers may see it then, with the crops I checked, and the dealer is told. 404 when there "
					+ "is no such product; 409 when it does not wait any more, the dealer changed it meanwhile, or it "
					+ "is my own.")
	void approve(@PathVariable long id, @Valid @RequestBody ApproveProductRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.products.approve(id, request.version(), userId(user), request.verifiedCrops());
	}

	@PostMapping("/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Refuse a dealer product with a reason",
			description = "The dealer reads the reason and can correct the product. 404 and 409 as for approving.")
	void reject(@PathVariable long id, @Valid @RequestBody RejectProductRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.products.reject(id, request.version(), userId(user), request.reason());
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
