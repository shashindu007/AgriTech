package lk.agritech.connect.admin.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.admin.internal.web.dto.SaveCropRequest;
import lk.agritech.connect.admin.internal.web.dto.SaveVarietyRequest;
import lk.agritech.connect.admin.internal.web.dto.UpdateListNamesRequest;
import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.CropsApi;
import lk.agritech.connect.crops.VarietyResponse;
import lk.agritech.connect.shared.masterdata.DistrictResponse;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.shared.masterdata.UnitResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The administrator's master lists (ATC-098): crops and varieties, districts and units.
 * Items can be added (crops and varieties), edited and deactivated, never deleted, so old
 * records keep their names. Every endpoint is for administrators only.
 * <p>
 * Each module changes its own tables: this controller only asks {@link CropsApi} (crops
 * module) and {@link MasterDataService} (shared module).
 */
@RestController
@RequestMapping("/api/admin/master-lists")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "admin")
class MasterListController {

	private final CropsApi crops;

	private final MasterDataService masterData;

	MasterListController(CropsApi crops, MasterDataService masterData) {
		this.crops = crops;
		this.masterData = masterData;
	}

	// --- Crops
	// ---------------------------------------------------------------------------

	@GetMapping("/crops")
	@Operation(summary = "List all crops, also deactivated ones")
	List<CropResponse> crops() {
		return this.crops.listCrops(true);
	}

	@PostMapping("/crops")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a crop")
	CropResponse createCrop(@Valid @RequestBody SaveCropRequest request) {
		return this.crops.createCrop(request.toDetails());
	}

	@PutMapping("/crops/{cropId}")
	@Operation(summary = "Change a crop")
	CropResponse updateCrop(@PathVariable int cropId, @Valid @RequestBody SaveCropRequest request) {
		return this.crops.updateCrop(cropId, request.toDetails());
	}

	@PostMapping("/crops/{cropId}/deactivate")
	@Operation(summary = "Deactivate a crop", description = "New forms no longer offer it. Old records keep it.")
	CropResponse deactivateCrop(@PathVariable int cropId) {
		return this.crops.setCropActive(cropId, false);
	}

	@PostMapping("/crops/{cropId}/activate")
	@Operation(summary = "Activate a crop again")
	CropResponse activateCrop(@PathVariable int cropId) {
		return this.crops.setCropActive(cropId, true);
	}

	// --- Varieties
	// -----------------------------------------------------------------------

	@GetMapping("/crops/{cropId}/varieties")
	@Operation(summary = "List all varieties of a crop, also deactivated ones")
	List<VarietyResponse> varieties(@PathVariable int cropId) {
		return this.crops.listVarieties(cropId, true);
	}

	@PostMapping("/crops/{cropId}/varieties")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a variety to a crop")
	VarietyResponse createVariety(@PathVariable int cropId, @Valid @RequestBody SaveVarietyRequest request) {
		return this.crops.createVariety(cropId, request.toNames());
	}

	@PutMapping("/varieties/{varietyId}")
	@Operation(summary = "Change a variety")
	VarietyResponse updateVariety(@PathVariable int varietyId, @Valid @RequestBody SaveVarietyRequest request) {
		return this.crops.updateVariety(varietyId, request.toNames());
	}

	@PostMapping("/varieties/{varietyId}/deactivate")
	@Operation(summary = "Deactivate a variety", description = "New forms no longer offer it. Old records keep it.")
	VarietyResponse deactivateVariety(@PathVariable int varietyId) {
		return this.crops.setVarietyActive(varietyId, false);
	}

	@PostMapping("/varieties/{varietyId}/activate")
	@Operation(summary = "Activate a variety again")
	VarietyResponse activateVariety(@PathVariable int varietyId) {
		return this.crops.setVarietyActive(varietyId, true);
	}

	// --- Districts (fixed list: names and active flag only)
	// -------------------------------

	@GetMapping("/districts")
	@Operation(summary = "List all districts, also deactivated ones")
	List<DistrictResponse> districts() {
		return this.masterData.listDistricts(true);
	}

	@PutMapping("/districts/{districtId}")
	@Operation(summary = "Change the names of a district")
	DistrictResponse renameDistrict(@PathVariable short districtId,
			@Valid @RequestBody UpdateListNamesRequest request) {
		return this.masterData.renameDistrict(districtId, request.toNames());
	}

	@PostMapping("/districts/{districtId}/deactivate")
	@Operation(summary = "Deactivate a district", description = "New forms no longer offer it. Old records keep it.")
	DistrictResponse deactivateDistrict(@PathVariable short districtId) {
		return this.masterData.setDistrictActive(districtId, false);
	}

	@PostMapping("/districts/{districtId}/activate")
	@Operation(summary = "Activate a district again")
	DistrictResponse activateDistrict(@PathVariable short districtId) {
		return this.masterData.setDistrictActive(districtId, true);
	}

	// --- Units (fixed list: names and active flag only)
	// -----------------------------------

	@GetMapping("/units")
	@Operation(summary = "List all units, also deactivated ones")
	List<UnitResponse> units() {
		return this.masterData.listUnits(true);
	}

	@PutMapping("/units/{unitId}")
	@Operation(summary = "Change the names of a unit", description = "Code, kind and factor stay the same.")
	UnitResponse renameUnit(@PathVariable short unitId, @Valid @RequestBody UpdateListNamesRequest request) {
		return this.masterData.renameUnit(unitId, request.toNames());
	}

	@PostMapping("/units/{unitId}/deactivate")
	@Operation(summary = "Deactivate a unit", description = "New forms no longer offer it. Old records keep it.")
	UnitResponse deactivateUnit(@PathVariable short unitId) {
		return this.masterData.setUnitActive(unitId, false);
	}

	@PostMapping("/units/{unitId}/activate")
	@Operation(summary = "Activate a unit again")
	UnitResponse activateUnit(@PathVariable short unitId) {
		return this.masterData.setUnitActive(unitId, true);
	}

}
