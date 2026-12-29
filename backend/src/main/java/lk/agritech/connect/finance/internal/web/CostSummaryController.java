package lk.agritech.connect.finance.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.finance.internal.service.CostSummaryService;
import lk.agritech.connect.finance.internal.web.dto.CycleCostsResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * What a farmer's crops cost (ATC-026), their estimated result (ATC-028), and the
 * expected and actual harvest (ATC-029). Only farmers may call it; a crop cycle of
 * someone else is a 404.
 */
@RestController
@RequestMapping("/api/finance/cycles")
@Tag(name = "finance")
@PreAuthorize("hasRole('FARMER')")
class CostSummaryController {

	private final CostSummaryService service;

	CostSummaryController(CostSummaryService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "What each of my crops cost",
			description = "Every crop cycle on my plots, also finished ones and ones on removed plots, with its total "
					+ "and the kinds of cost. Growing crops first, then the newest planting.")
	List<CycleCostsResponse> list(@AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user));
	}

	@GetMapping("/{id}/summary")
	@Operation(summary = "What one of my crops cost",
			description = "The total, the kinds of cost, the largest first, the income, the estimated result, "
					+ "and the expected and actual harvest. 404 when the crop cycle is not mine.")
	CycleCostsResponse summary(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.get(id, userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
