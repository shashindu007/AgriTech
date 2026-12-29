package lk.agritech.connect.guidance.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.service.OfficerGuidanceService;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFormOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.MyGuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.SaveGuidanceArticleRequest;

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

/**
 * Local advice of the signed-in agricultural officer (ATC-041). An account gets this role
 * only after an administrator approved it (ATC-090). There is no way to publish here:
 * that stays with administrators ({@link AdminGuidanceController}).
 */
@RestController
@RequestMapping("/api/guidance/articles/mine")
@Tag(name = "guidance")
@PreAuthorize("hasRole('OFFICER')")
class MyGuidanceController {

	private final OfficerGuidanceService service;

	MyGuidanceController(OfficerGuidanceService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List the advice I wrote, newest change first")
	AdminGuidanceListResponse list(
			@Parameter(description = "Only advice in this status.") @RequestParam(
					required = false) ArticleStatus status,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, @AuthenticationPrincipal Jwt officer) {
		return this.service.list(status, userId(officer), page, size);
	}

	@GetMapping("/form-options")
	@Operation(summary = "Choices for the advice form",
			description = "Every active crop, every district, and the topics that always tell farmers to contact an "
					+ "officer.")
	GuidanceFormOptionsResponse formOptions() {
		return this.service.formOptions();
	}

	@GetMapping("/{id}")
	@Operation(summary = "One advice I wrote, in any status", description = "404 when somebody else wrote it.")
	MyGuidanceArticleResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt officer) {
		return this.service.get(id, userId(officer));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Write new advice, as a draft",
			description = "Farmers see it only after an administrator publishes it.")
	MyGuidanceArticleResponse create(@Valid @RequestBody SaveGuidanceArticleRequest request,
			@AuthenticationPrincipal Jwt officer) {
		return this.service.create(request, userId(officer));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change a draft I wrote",
			description = "404 when somebody else wrote it. 409 when it is not a draft any more.")
	MyGuidanceArticleResponse update(@PathVariable long id, @Valid @RequestBody SaveGuidanceArticleRequest request,
			@AuthenticationPrincipal Jwt officer) {
		return this.service.update(id, request, userId(officer));
	}

	@PostMapping("/{id}/submit")
	@Operation(summary = "Send a draft I wrote for review",
			description = "404 when somebody else wrote it. 409 when it is not a draft or has no source.")
	MyGuidanceArticleResponse submit(@PathVariable long id, @AuthenticationPrincipal Jwt officer) {
		return this.service.submit(id, userId(officer));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt token) {
		return Long.parseLong(token.getSubject());
	}

}
