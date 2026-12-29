package lk.agritech.connect.inputshop.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.inputshop.internal.service.DealerShopService;
import lk.agritech.connect.inputshop.internal.web.dto.DealerShopResponse;
import lk.agritech.connect.inputshop.internal.web.dto.MyShopResponse;
import lk.agritech.connect.inputshop.internal.web.dto.ShopDetails;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The shop of a dealer: written by the dealer, read by farmers (ATC-077). */
@RestController
@RequestMapping("/api/inputshop")
@Tag(name = "inputshop")
class DealerShopController {

	private final DealerShopService service;

	DealerShopController(DealerShopService service) {
		this.service = service;
	}

	@GetMapping("/dealer-profile")
	@PreAuthorize("hasRole('DEALER')")
	@Operation(summary = "My shop", description = "The shop is null until it is saved for the first time.")
	MyShopResponse mine(@AuthenticationPrincipal Jwt user) {
		return this.service.mine(dealerId(user));
	}

	@PutMapping("/dealer-profile")
	@PreAuthorize("hasRole('DEALER')")
	@Operation(summary = "Save my shop",
			description = "Everything here is public. The business name and district are changed on the application "
					+ "(/api/accounts/application), because an administrator checks them.")
	MyShopResponse save(@Valid @RequestBody ShopDetails request, @AuthenticationPrincipal Jwt user) {
		return this.service.save(dealerId(user), request);
	}

	@GetMapping("/dealers/{id}")
	@PreAuthorize("isAuthenticated()")
	@Operation(summary = "The shop of a dealer",
			description = "404 when there is no shop, or the dealer is not approved or is suspended.")
	DealerShopResponse find(@PathVariable long id) {
		return this.service.find(id);
	}

	private static long dealerId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
