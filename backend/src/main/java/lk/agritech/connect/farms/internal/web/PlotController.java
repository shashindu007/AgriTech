package lk.agritech.connect.farms.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.farms.internal.service.PlotService;
import lk.agritech.connect.farms.internal.web.dto.CreatePlotRequest;
import lk.agritech.connect.farms.internal.web.dto.PlotChangeResponse;
import lk.agritech.connect.farms.internal.web.dto.PlotResponse;
import lk.agritech.connect.farms.internal.web.dto.UpdatePlotRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * The plots on a farmer's own farms (ATC-010). Only farmers may call it; a plot or farm
 * of someone else is a 404.
 */
@RestController
@RequestMapping("/api/farms/plots")
@Tag(name = "farms")
@PreAuthorize("hasRole('FARMER')")
class PlotController {

	private final PlotService service;

	PlotController(PlotService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List my plots",
			description = "Plots in use on all my farms, or on one farm with farmId (404 when the farm is not mine).")
	List<PlotResponse> list(@RequestParam(required = false) Long farmId, @AuthenticationPrincipal Jwt user) {
		return this.service.list(FarmController.userId(user), farmId);
	}

	@GetMapping("/{id}")
	@Operation(summary = "One of my plots", description = "404 when there is no such plot, it is archived or not mine.")
	PlotResponse get(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.get(id, FarmController.userId(user));
	}

	@GetMapping("/{id}/changes")
	@Operation(summary = "The history of one of my plots",
			description = "When it was added and each change to its name, area, place, soil and water, newest first "
					+ "(at most 200). The place is only said to be saved, moved or removed, never where. 404 when "
					+ "the plot is not mine or is archived.")
	List<PlotChangeResponse> changes(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.changes(id, FarmController.userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a plot to one of my farms",
			description = "The area is saved as entered and in square metres, or calculated from a length and "
					+ "width. 404 when the farm is not mine; 400 "
					+ "VALIDATION_FAILED when a field breaks a rule or the unit is not a land area unit; 409 when the "
					+ "farm already has a plot with this name.")
	PlotResponse create(@Valid @RequestBody CreatePlotRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(FarmController.userId(user), request);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change one of my plots",
			description = "Name, area and place. A place that is left out is removed. 404 when the plot is not mine; 409 when another plot on the farm has the "
					+ "new name.")
	PlotResponse update(@PathVariable long id, @Valid @RequestBody UpdatePlotRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.update(id, FarmController.userId(user), request);
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Remove one of my plots",
			description = "The plot is archived, not deleted, so its records stay. It no longer shows in lists. "
					+ "404 when the plot is not mine or already removed.")
	void archive(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		this.service.archive(id, FarmController.userId(user));
	}

}
