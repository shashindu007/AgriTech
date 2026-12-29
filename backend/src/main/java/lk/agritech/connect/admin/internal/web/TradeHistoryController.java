package lk.agritech.connect.admin.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.admin.internal.service.TradeHistoryService;
import lk.agritech.connect.admin.internal.web.dto.TradeHistoryResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What happened to an offer and its order (ATC-075). Only for administrators. */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "admin")
@PreAuthorize("hasRole('ADMIN')")
class TradeHistoryController {

	private final TradeHistoryService service;

	TradeHistoryController(TradeHistoryService service) {
		this.service = service;
	}

	@GetMapping("/offers/{id}/history")
	@Operation(summary = "The history of an offer",
			description = "Also of the order it became. The oldest change first. 404 when there is no such offer.")
	TradeHistoryResponse ofOffer(@PathVariable long id) {
		return this.service.ofOffer(id);
	}

	@GetMapping("/orders/{id}/history")
	@Operation(summary = "The history of an order",
			description = "Also of the offer it came from. The oldest change first. 404 when there is no such order.")
	TradeHistoryResponse ofOrder(@PathVariable long id) {
		return this.service.ofOrder(id);
	}

}
