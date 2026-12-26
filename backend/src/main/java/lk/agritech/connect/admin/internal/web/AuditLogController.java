package lk.agritech.connect.admin.internal.web;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.admin.internal.service.AuditLogService;
import lk.agritech.connect.admin.internal.web.dto.AuditLogFilterOptionsResponse;
import lk.agritech.connect.admin.internal.web.dto.AuditLogPageResponse;
import lk.agritech.connect.shared.audit.AuditSearch;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The audit history of every module (ATC-097): who changed what, when, why, before and
 * after. Only administrators may read it. Nobody can change or remove a row.
 */
@RestController
@RequestMapping("/api/admin/audit-logs")
@Tag(name = "admin")
@PreAuthorize("hasRole('ADMIN')")
class AuditLogController {

	private final AuditLogService service;

	AuditLogController(AuditLogService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Search the audit history",
			description = "The newest first, 20 per page. Every filter is optional. The days are days in Sri Lanka "
					+ "and include the last one. 400 VALIDATION_FAILED when the last day is before the first one.")
	AuditLogPageResponse search(@RequestParam(required = false) @Size(max = 60) String action,
			@RequestParam(required = false) @Size(max = 60) String entity,
			@RequestParam(required = false) @Min(1) Long entityId, @RequestParam(required = false) @Min(1) Long actorId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page) {
		AuditSearch search = new AuditSearch(orNull(action), orNull(entity), entityId, actorId, from, to);
		return this.service.search(search, page);
	}

	@GetMapping("/filter-options")
	@Operation(summary = "Actions and tables for the audit search",
			description = "Only the ones that have at least one row.")
	AuditLogFilterOptionsResponse filterOptions() {
		return this.service.filterOptions();
	}

	/** An empty choice in the form means "any". */
	private static String orNull(String value) {
		return StringUtils.hasText(value) ? value.strip() : null;
	}

}
