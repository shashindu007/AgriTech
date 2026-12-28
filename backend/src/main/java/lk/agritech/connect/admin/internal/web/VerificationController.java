package lk.agritech.connect.admin.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.admin.internal.domain.VerificationGroup;
import lk.agritech.connect.admin.internal.domain.VerificationQueue;
import lk.agritech.connect.admin.internal.service.VerificationQueueService;
import lk.agritech.connect.admin.internal.web.dto.VerificationCountsResponse;
import lk.agritech.connect.admin.internal.web.dto.VerificationPageResponse;
import lk.agritech.connect.admin.internal.web.dto.VerificationReasonRequest;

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
 * Administrators verify dealers, officers, farmers and buyers (ATC-090, ATC-091). Only
 * they may call these: the accounts module does not check who is asking.
 */
@RestController
@RequestMapping("/api/admin/verifications")
@Tag(name = "admin")
@PreAuthorize("hasRole('ADMIN')")
class VerificationController {

	private final VerificationQueueService service;

	private final AccountsApi accounts;

	VerificationController(VerificationQueueService service, AccountsApi accounts) {
		this.service = service;
		this.accounts = accounts;
	}

	@GetMapping
	@Operation(summary = "Waiting or approved verification requests",
			description = "10 per page. Waiting ones come with the longest waiting first, approved ones with the "
					+ "newest first.")
	VerificationPageResponse find(@RequestParam VerificationGroup type,
			@RequestParam(defaultValue = "PENDING") VerificationQueue status,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page, @AuthenticationPrincipal Jwt user) {
		return this.service.find(type, status, page, userId(user));
	}

	@GetMapping("/counts")
	@Operation(summary = "How many verification requests wait")
	VerificationCountsResponse counts() {
		return this.service.countWaiting();
	}

	@PostMapping("/{id}/approve")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Approve a verification request",
			description = "The user gets the badge and is told. 404 when the request is not there any more, for "
					+ "example because the user changed the details; 409 when it was decided already or is my own.")
	void approve(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		this.accounts.approveVerification(id, userId(user));
	}

	@PostMapping("/{id}/reject")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Refuse a verification request with a reason",
			description = "The user reads the reason and can ask again. 404 and 409 as for approving.")
	void reject(@PathVariable long id, @Valid @RequestBody VerificationReasonRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.accounts.rejectVerification(id, userId(user), request.reason());
	}

	@PostMapping("/{id}/remove")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Remove a verification badge with a reason",
			description = "A dealer or officer also loses the role and has to sign in again. 404 when there is no "
					+ "such request; 409 when it is not approved.")
	void remove(@PathVariable long id, @Valid @RequestBody VerificationReasonRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.accounts.removeVerification(id, userId(user), request.reason());
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
