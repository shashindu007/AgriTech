package lk.agritech.connect.admin.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.admin.internal.service.ModerationQueueService;
import lk.agritech.connect.admin.internal.service.ModerationService;
import lk.agritech.connect.admin.internal.web.dto.DecideReportRequest;
import lk.agritech.connect.admin.internal.web.dto.ModerationActionPageResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationCountsResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationListingPageResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationReasonRequest;
import lk.agritech.connect.admin.internal.web.dto.ReportCasePageResponse;
import lk.agritech.connect.admin.internal.web.dto.SuspendedUserPageResponse;
import lk.agritech.connect.marketplace.ModeratedStatus;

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
 * Administrators handle reports (ATC-092) and moderate listings (ATC-093). Only they may
 * call these: the accounts and marketplace modules do not check who is asking. Users send
 * reports to {@link ReportController}.
 */
@RestController
@RequestMapping("/api/admin/moderation")
@Tag(name = "admin")
@PreAuthorize("hasRole('ADMIN')")
class ModerationController {

	private final ModerationQueueService queue;

	private final ModerationService moderation;

	ModerationController(ModerationQueueService queue, ModerationService moderation) {
		this.queue = queue;
		this.moderation = moderation;
	}

	@GetMapping("/counts")
	@Operation(summary = "How many reported listings and users wait")
	ModerationCountsResponse counts() {
		return this.queue.count();
	}

	@GetMapping("/cases")
	@Operation(summary = "Open reports, together for each listing or user",
			description = "10 per page, the longest waiting first.")
	ReportCasePageResponse cases(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
			@AuthenticationPrincipal Jwt user) {
		return this.queue.findCases(page, userId(user));
	}

	@GetMapping("/actions")
	@Operation(summary = "What was decided", description = "10 per page, the newest first.")
	ModerationActionPageResponse actions(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page) {
		return this.queue.findActions(page);
	}

	@GetMapping("/suspended-users")
	@Operation(summary = "Suspended accounts", description = "10 per page, the newest first.")
	SuspendedUserPageResponse suspended(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page) {
		return this.queue.findSuspended(page);
	}

	@PostMapping("/reports/{id}/decision")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(
			summary = "Dismiss, warn, hide or remove the listing, say it was handled already, or suspend the account",
			description = "Send the newest report of the case: it and the older ones are closed. A decision about a "
					+ "listing closes only the reports that name it; listingId says which one. 404 when there is "
					+ "no such report; 409 when it was handled already, is about me, or the decision is not "
					+ "possible any more.")
	void decide(@PathVariable long id, @Valid @RequestBody DecideReportRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.moderation.decide(id, request.decision(), request.listingId(), request.reason(), userId(user));
	}

	@GetMapping("/listings")
	@Operation(summary = "Listings of all farmers in a status",
			description = "10 per page, the newest first. Drafts are never shown.")
	ModerationListingPageResponse listings(@RequestParam(defaultValue = "ACTIVE") ModeratedStatus status,
			@Parameter(description = "Words from a crop or variety name in English, Sinhala or Tamil. Every word "
					+ "must match.") @RequestParam(required = false) @Size(max = 100,
							message = "Keep the search to 100 characters or fewer.") String q,
			@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page, @AuthenticationPrincipal Jwt user) {
		return this.queue.findListings(status, q, page, userId(user));
	}

	@PostMapping("/listings/{id}/hide")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Hide a listing without a report",
			description = "The farmer reads the reason. 409 when it is not on the market, or is my own.")
	void hide(@PathVariable long id, @Valid @RequestBody ModerationReasonRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.moderation.hideListing(id, request.reason(), userId(user));
	}

	@PostMapping("/listings/{id}/remove")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Remove a listing for good, without a report",
			description = "The farmer reads the reason. Open offers end and their buyers are told; orders stay. 409 "
					+ "when it is a draft or over already, or is my own.")
	void remove(@PathVariable long id, @Valid @RequestBody ModerationReasonRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.moderation.removeListing(id, request.reason(), userId(user));
	}

	@PostMapping("/listings/{id}/show-again")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "End the hiding of a listing",
			description = "The listing is paused then; its farmer publishes it. 409 when it is not hidden.")
	void showAgain(@PathVariable long id, @Valid @RequestBody ModerationReasonRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.moderation.showAgain(id, request.reason(), userId(user));
	}

	@PostMapping("/users/{id}/lift-suspension")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Open a suspended account again", description = "409 when it is not suspended.")
	void liftSuspension(@PathVariable long id, @Valid @RequestBody ModerationReasonRequest request,
			@AuthenticationPrincipal Jwt user) {
		this.moderation.liftSuspension(id, request.reason(), userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
