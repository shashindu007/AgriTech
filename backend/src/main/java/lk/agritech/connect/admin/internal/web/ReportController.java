package lk.agritech.connect.admin.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.admin.internal.service.ReportService;
import lk.agritech.connect.admin.internal.web.dto.CreateReportRequest;
import lk.agritech.connect.admin.internal.web.dto.ReportReceivedResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Users report a listing or its seller (ATC-062). This is the one address under
 * {@code /api/admin} that is not only for administrators: the reports belong to this
 * module, and everyone who is signed in may send one. Reading and handling them is for
 * administrators only (ATC-092).
 */
@RestController
@RequestMapping("/api/admin/reports")
@Tag(name = "admin")
class ReportController {

	private final ReportService service;

	ReportController(ReportService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@PreAuthorize("isAuthenticated()")
	@Operation(summary = "Report a listing or its seller",
			description = "For every signed-in user. The reason OTHER needs details. 404 when the listing is not "
					+ "active; 409 REPORT_EXISTS when I already have an open report about it (about a "
					+ "seller: from the same listing), CONFLICT when the listing is mine.")
	ReportReceivedResponse create(@Valid @RequestBody CreateReportRequest request, @AuthenticationPrincipal Jwt user) {
		// The subject of our access tokens is the user ID (AccessTokenIssuer)
		return this.service.create(Long.parseLong(user.getSubject()), request);
	}

}
