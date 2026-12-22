package lk.agritech.connect.guidance.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.service.GuidanceReviewService;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminGuidanceListResponse;
import lk.agritech.connect.guidance.internal.web.dto.CorrectGuidanceArticleRequest;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFormOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceReasonRequest;
import lk.agritech.connect.guidance.internal.web.dto.PublishGuidanceArticleRequest;
import lk.agritech.connect.guidance.internal.web.dto.SaveGuidanceArticleRequest;
import lk.agritech.connect.guidance.internal.web.dto.TranslateGuidanceArticleRequest;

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
 * Review and publish guidance (ATC-042). Only administrators write, review and publish
 * guidance in Release 1 (Architecture Design 12.1, row 5); officer drafting comes with
 * ATC-041 in Release 2.
 * <p>
 * A wrong step for the article's status (for example publishing a draft that was not
 * reviewed) is a 409 with what to do instead.
 */
@RestController
@RequestMapping("/api/admin/guidance/articles")
@Tag(name = "guidance")
@PreAuthorize("hasRole('ADMIN')")
class AdminGuidanceController {

	private final GuidanceReviewService service;

	AdminGuidanceController(GuidanceReviewService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List guidance in any status, newest change first",
			description = "Drafts, articles in review, published and archived ones. Filter by status for the "
					+ "review queue (IN_REVIEW).")
	AdminGuidanceListResponse list(
			@Parameter(description = "Only articles in this status.") @RequestParam(
					required = false) ArticleStatus status,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(status, page, size);
	}

	@GetMapping("/form-options")
	@Operation(summary = "Choices for the guidance article form",
			description = "Every crop and district, and the topics that always tell farmers to contact an "
					+ "officer. Stages, topics, types and languages are fixed lists.")
	GuidanceFormOptionsResponse formOptions() {
		return this.service.formOptions();
	}

	@GetMapping("/{id}")
	@Operation(summary = "One guidance article in any status, with its text and review details")
	AdminGuidanceArticleResponse get(@PathVariable long id) {
		return this.service.get(id);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Write a new guidance draft",
			description = "Not shown to farmers until it is reviewed and published. The source can be added later, "
					+ "but is needed before review.")
	AdminGuidanceArticleResponse create(@Valid @RequestBody SaveGuidanceArticleRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.create(request, userId(admin));
	}

	@PostMapping("/{id}/translations")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add the article in another language, as a new draft",
			description = "Copies the tags and the source; only the title and text are new. It is reviewed and "
					+ "published like any draft. 409 when the article already has this language or is archived.")
	AdminGuidanceArticleResponse translate(@PathVariable long id,
			@Valid @RequestBody TranslateGuidanceArticleRequest request, @AuthenticationPrincipal Jwt admin) {
		return this.service.translate(id, request, userId(admin));
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change a draft, or correct an article in review before publishing",
			description = "409 for a published article (correct it instead, with a reason) or an archived one. Tags are "
					+ "shared by every language version: 409 when they change while another version is published.")
	AdminGuidanceArticleResponse update(@PathVariable long id, @Valid @RequestBody SaveGuidanceArticleRequest request) {
		return this.service.update(id, request);
	}

	@PostMapping("/{id}/submit")
	@Operation(summary = "Send a draft for review", description = "409 when it is not a draft or has no source.")
	AdminGuidanceArticleResponse submit(@PathVariable long id) {
		return this.service.submit(id);
	}

	@PostMapping("/{id}/send-back")
	@Operation(summary = "Send an article in review back to draft, with what to fix",
			description = "The reason is shown to the writer and kept in the audit history.")
	AdminGuidanceArticleResponse sendBack(@PathVariable long id, @Valid @RequestBody GuidanceReasonRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.sendBack(id, request.cleanReason(), userId(admin));
	}

	@PostMapping("/{id}/publish")
	@Operation(summary = "Publish an article in review, so farmers can see it",
			description = "Keeps who reviewed it and when. 409 when it is not in review or has no source. A Sinhala "
					+ "safety article needs safetyWordingChecked (400 without it).")
	AdminGuidanceArticleResponse publish(@PathVariable long id,
			@RequestBody(required = false) PublishGuidanceArticleRequest request, @AuthenticationPrincipal Jwt admin) {
		boolean checked = request != null && Boolean.TRUE.equals(request.safetyWordingChecked());
		return this.service.publish(id, checked, userId(admin));
	}

	@PostMapping("/{id}/correct")
	@Operation(summary = "Correct published guidance, with the reason",
			description = "It stays published and keeps its first publish date; farmers see when it was updated. "
					+ "The language cannot change. Changed tags change on every language version. Kept in the "
					+ "audit history.")
	AdminGuidanceArticleResponse correct(@PathVariable long id,
			@Valid @RequestBody CorrectGuidanceArticleRequest request, @AuthenticationPrincipal Jwt admin) {
		return this.service.correct(id, request, userId(admin));
	}

	@PostMapping("/{id}/archive")
	@Operation(summary = "Take published guidance down, with the reason",
			description = "Farmers no longer see it. Kept in the audit history.")
	AdminGuidanceArticleResponse archive(@PathVariable long id, @Valid @RequestBody GuidanceReasonRequest request,
			@AuthenticationPrincipal Jwt admin) {
		return this.service.archive(id, request.cleanReason(), userId(admin));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt token) {
		return Long.parseLong(token.getSubject());
	}

}
