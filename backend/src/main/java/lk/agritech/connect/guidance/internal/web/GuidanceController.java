package lk.agritech.connect.guidance.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lk.agritech.connect.guidance.internal.domain.CropStage;
import lk.agritech.connect.guidance.internal.domain.GuidanceFilter;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;
import lk.agritech.connect.guidance.internal.domain.GuidanceTopic;
import lk.agritech.connect.guidance.internal.service.GuidanceService;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceArticleResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceFilterOptionsResponse;
import lk.agritech.connect.guidance.internal.web.dto.GuidanceListResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Published farming guidance by crop, crop stage and topic (ATC-039). Farmers read it;
 * officers and administrators read it too, as they review it (ATC-042).
 */
@RestController
@RequestMapping("/api/guidance/articles")
@Tag(name = "guidance")
class GuidanceController {

	private final GuidanceService service;

	GuidanceController(GuidanceService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize("hasAnyRole('FARMER', 'OFFICER', 'ADMIN')")
	@Operation(summary = "List published guidance (in farm work order)",
			description = "Only published guidance, each with its source and date. Every filter is optional. Each "
					+ "article comes once: in the chosen language, or in English when it is not translated yet.")
	GuidanceListResponse list(
			@Parameter(description = "Only guidance for this crop.") @RequestParam(required = false) @Positive(
					message = "Choose a crop from the list.") Integer cropId,
			@Parameter(description = "Only guidance for this crop stage.") @RequestParam(
					required = false) CropStage stage,
			@Parameter(description = "Only guidance on this topic.") @RequestParam(
					required = false) GuidanceTopic topic,
			@Parameter(description = "Only guidance tagged for this district (ATC-043).") @RequestParam(
					required = false) @Positive(message = "Choose a district from the list.") Integer districtId,
			@Parameter(description = "The reader's language.") @RequestParam(
					defaultValue = "SI") GuidanceLanguage language,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		return this.service.list(new GuidanceFilter(cropId, stage, topic, districtId), language, page, size);
	}

	@GetMapping("/{id}")
	@PreAuthorize("hasAnyRole('FARMER', 'OFFICER', 'ADMIN')")
	@Operation(summary = "One published guidance article with its text",
			description = "404 when there is no published article with this ID; drafts are never shown.")
	GuidanceArticleResponse get(@PathVariable long id) {
		return this.service.get(id);
	}

	@GetMapping("/filter-options")
	@PreAuthorize("hasAnyRole('FARMER', 'OFFICER', 'ADMIN')")
	@Operation(summary = "Crops and districts to filter guidance by",
			description = "Only crops and districts that have published guidance. Stages and topics are fixed "
					+ "lists.")
	GuidanceFilterOptionsResponse filterOptions() {
		return this.service.filterOptions();
	}

}
