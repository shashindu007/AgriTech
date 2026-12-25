package lk.agritech.connect.shared.masterdata;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * District and unit lists for the dropdowns in every form (ATC-098). Any signed-in user
 * may read them. Administrators change them through {@code /api/admin/master-lists}.
 */
@RestController
@RequestMapping("/api/shared")
@PreAuthorize("isAuthenticated()")
@Tag(name = "shared")
class MasterDataController {

	private final MasterDataService service;

	MasterDataController(MasterDataService service) {
		this.service = service;
	}

	@GetMapping("/districts")
	@Operation(summary = "List active districts", description = "For dropdowns. In their fixed order (by province).")
	List<DistrictResponse> districts() {
		return this.service.listDistricts(false);
	}

	@GetMapping("/units")
	@Operation(summary = "List active units",
			description = "For dropdowns. Grouped by kind: area, weight, volume, count.")
	List<UnitResponse> units() {
		return this.service.listUnits(false);
	}

}
