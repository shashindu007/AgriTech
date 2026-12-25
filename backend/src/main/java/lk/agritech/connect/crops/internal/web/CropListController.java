package lk.agritech.connect.crops.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.CropsApi;
import lk.agritech.connect.crops.VarietyResponse;
import lk.agritech.connect.crops.internal.service.HarvestService;
import lk.agritech.connect.crops.internal.web.dto.QualityGradeResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The crop list for dropdowns in every form (ATC-098). Any signed-in user may read it.
 * Administrators change it through {@code /api/admin/master-lists}.
 */
@RestController
@RequestMapping("/api/crops/crops")
@PreAuthorize("isAuthenticated()")
@Tag(name = "crops")
class CropListController {

	private final CropsApi crops;

	private final HarvestService harvests;

	CropListController(CropsApi crops, HarvestService harvests) {
		this.crops = crops;
		this.harvests = harvests;
	}

	@GetMapping
	@Operation(summary = "List active crops", description = "For dropdowns, by English name.")
	List<CropResponse> list() {
		return this.crops.listCrops(false);
	}

	@GetMapping("/{cropId}")
	@Operation(summary = "One crop",
			description = "Also answers for a deactivated crop, so old records can still show its name.")
	CropResponse find(@PathVariable int cropId) {
		return this.crops.findCrop(cropId);
	}

	@GetMapping("/{cropId}/varieties")
	@Operation(summary = "List the active varieties of a crop", description = "For dropdowns, by English name.")
	List<VarietyResponse> varieties(@PathVariable int cropId) {
		return this.crops.listVarieties(cropId, false);
	}

	@GetMapping("/{cropId}/quality-grades")
	@Operation(summary = "List the quality grades of a crop",
			description = "For dropdowns, by code: the grades of this crop and the ones for all crops (ATC-022).")
	List<QualityGradeResponse> qualityGrades(@PathVariable int cropId) {
		return this.harvests.listGrades(cropId);
	}

}
