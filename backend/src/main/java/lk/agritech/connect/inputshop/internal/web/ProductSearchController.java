package lk.agritech.connect.inputshop.internal.web;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.inputshop.internal.domain.ProductFilter;
import lk.agritech.connect.inputshop.internal.service.ProductSearchService;
import lk.agritech.connect.inputshop.internal.web.dto.ProductDetailsResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductFilterOptionsResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ProductSearchResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Farmers search the supplies of dealers (ATC-080). Administrators can see what farmers
 * see.
 */
@RestController
@RequestMapping("/api/inputshop/products")
@Tag(name = "inputshop")
@PreAuthorize("hasAnyRole('FARMER', 'ADMIN')")
class ProductSearchController {

	private final ProductSearchService service;

	ProductSearchController(ProductSearchService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Search the supplies of verified dealers",
			description = "Every filter is optional, and a product must match all of them. What is out of stock comes "
					+ "last, then the last approved comes first.")
	ProductSearchResponse search(
			@Parameter(description = "Only this category.") @RequestParam(required = false) @Positive(
					message = "Choose a category from the list.") Integer categoryId,
			@Parameter(description = "Only products an administrator checked for this crop.") @RequestParam(
					required = false) @Positive(message = "Choose a crop from the list.") Integer cropId,
			@Parameter(description = "Only from dealers in this district.") @RequestParam(required = false) @Positive(
					message = "Choose a district from the list.") Integer districtId,
			@Parameter(description = "At least this many rupees for one package.") @RequestParam(
					required = false) @Positive(message = "Enter an amount above 0.") @Digits(integer = 10,
							fraction = 2, message = "Use at most 2 decimals.") BigDecimal minPrice,
			@Parameter(description = "At most this many rupees for one package.") @RequestParam(
					required = false) @Positive(message = "Enter an amount above 0.") @Digits(integer = 10,
							fraction = 2, message = "Use at most 2 decimals.") BigDecimal maxPrice,
			@Parameter(description = "True: leave out what is out of stock.") @RequestParam(
					defaultValue = "false") boolean inStock,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.search(new ProductFilter(categoryId, cropId, districtId, minPrice, maxPrice, inStock), page,
				size);
	}

	@GetMapping("/filter-options")
	@Operation(summary = "Categories, crops and districts to filter the supplies by",
			description = "Only the ones that have at least one product farmers can see.")
	ProductFilterOptionsResponse filterOptions() {
		return this.service.filterOptions();
	}

	@GetMapping("/{id}")
	@Operation(summary = "One product of a verified dealer",
			description = "With all photos and the shop. 404 when farmers cannot see it.")
	ProductDetailsResponse findProduct(@PathVariable long id) {
		return this.service.find(id);
	}

}
