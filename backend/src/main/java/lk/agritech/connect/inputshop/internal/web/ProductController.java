package lk.agritech.connect.inputshop.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.inputshop.internal.service.ProductService;
import lk.agritech.connect.inputshop.internal.web.dto.ProductCategoryResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductResponse;
import lk.agritech.connect.inputshop.internal.web.dto.SaveProductRequest;
import lk.agritech.connect.inputshop.internal.web.dto.UpdateStockAndPriceRequest;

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

/** A dealer's own products (ATC-078). Only dealers may call it. */
@RestController
@RequestMapping("/api/inputshop")
@Tag(name = "inputshop")
@PreAuthorize("hasRole('DEALER')")
class ProductController {

	private final ProductService service;

	ProductController(ProductService service) {
		this.service = service;
	}

	@GetMapping("/product-categories")
	@Operation(summary = "Permitted categories", description = "A product must be in one of them.")
	List<ProductCategoryResponse> listProductCategories() {
		return this.service.categories();
	}

	@GetMapping("/products/mine")
	@Operation(summary = "My products", description = "In every status, the newest first.")
	List<ProductResponse> listMyProducts(@AuthenticationPrincipal Jwt user) {
		return this.service.listMine(userId(user));
	}

	@PostMapping("/products")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a product",
			description = "Only for verified dealers (403). It is PENDING_REVIEW until an administrator approves it.")
	ProductResponse createProduct(@Valid @RequestBody SaveProductRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(userId(user), request);
	}

	@PutMapping("/products/{id}")
	@Operation(summary = "Change a product",
			description = "An approved product is PENDING_REVIEW again, unless only its price or stock changed. "
					+ "404 when it is not mine; 409 when it was changed in the meantime.")
	ProductResponse updateProduct(@PathVariable long id, @Valid @RequestBody SaveProductRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.update(id, userId(user), request);
	}

	@PutMapping("/products/{id}/stock-and-price")
	@Operation(summary = "Change only the price and stock of a product",
			description = "An approved product stays approved, and orders already placed keep their price. 404 when "
					+ "it is not mine; 409 when it was changed in the meantime.")
	ProductResponse updateStockAndPrice(@PathVariable long id, @Valid @RequestBody UpdateStockAndPriceRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.updateStockAndPrice(id, userId(user), request);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
