package lk.agritech.connect.guidance.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.guidance.internal.service.AnnouncementService;
import lk.agritech.connect.guidance.internal.web.dto.AdminAnnouncementListResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminAnnouncementResponse;
import lk.agritech.connect.guidance.internal.web.dto.CorrectAnnouncementRequest;
import lk.agritech.connect.guidance.internal.web.dto.CreateAnnouncementRequest;
import lk.agritech.connect.guidance.internal.web.dto.EndAnnouncementRequest;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Administrators publish, correct and end announcements (ATC-095). */
@RestController
@RequestMapping("/api/admin/announcements")
@Tag(name = "guidance")
@PreAuthorize("hasRole('ADMIN')")
class AdminAnnouncementController {

	private final AnnouncementService service;

	AdminAnnouncementController(AnnouncementService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List all announcements, the latest first day first",
			description = "Also the planned ones and the ones that are over.")
	AdminAnnouncementListResponse list(@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(page, size);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Publish an announcement", description = "Its audience sees it from the first day.")
	AdminAnnouncementResponse publish(@Valid @RequestBody CreateAnnouncementRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.publish(request.content(), userId(admin));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Correct an announcement, with the reason",
			description = "409 when it is over, nothing was changed, or somebody changed it since it was opened. "
					+ "Kept in the audit history.")
	AdminAnnouncementResponse correct(@PathVariable long id, @Valid @RequestBody CorrectAnnouncementRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.correct(id, request.content(), request.version(), request.reason().strip(), userId(admin));
	}

	@PostMapping("/{id}/end")
	@Operation(summary = "End an announcement now, with the reason",
			description = "Nobody sees it any more, but it stays in the list. 409 when it is already over.")
	AdminAnnouncementResponse end(@PathVariable long id, @Valid @RequestBody EndAnnouncementRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.end(id, request.reason().strip(), userId(admin));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt admin) {
		return Long.parseLong(admin.getSubject());
	}

}
