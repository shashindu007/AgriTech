package lk.agritech.connect.admin.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.admin.internal.service.StatisticsService;
import lk.agritech.connect.admin.internal.web.dto.StatisticsResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** How the platform is used (ATC-096). Only for administrators. */
@RestController
@RequestMapping("/api/admin/statistics")
@Tag(name = "admin")
@PreAuthorize("hasRole('ADMIN')")
class StatisticsController {

	private final StatisticsService service;

	StatisticsController(StatisticsService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Totals of the platform",
			description = "Now, and of the last 7, 30 or 90 days with today. Without personal data.")
	StatisticsResponse read(@RequestParam(defaultValue = "30") int days) {
		return this.service.read(days);
	}

}
