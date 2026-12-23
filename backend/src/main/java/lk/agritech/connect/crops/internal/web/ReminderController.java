package lk.agritech.connect.crops.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.crops.internal.domain.ReminderStatus;
import lk.agritech.connect.crops.internal.service.ReminderService;
import lk.agritech.connect.crops.internal.web.dto.FinishedReminderResponse;
import lk.agritech.connect.crops.internal.web.dto.ReminderResponse;
import lk.agritech.connect.crops.internal.web.dto.SaveReminderRequest;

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
 * A farmer's own task reminders (ATC-036). Only farmers may call it; a reminder, crop or
 * plot of someone else is a 404.
 */
@RestController
@RequestMapping("/api/crops/reminders")
@Tag(name = "crops")
@PreAuthorize("hasRole('FARMER')")
class ReminderController {

	private final ReminderService service;

	ReminderController(ReminderService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "List my reminders",
			description = "OPEN: all of them, the earliest first. DONE: the last 50 I finished.")
	List<ReminderResponse> list(@RequestParam(defaultValue = "OPEN") ReminderStatus status,
			@AuthenticationPrincipal Jwt user) {
		return this.service.list(userId(user), status);
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a reminder",
			description = "For a crop or a plot, never both; only OTHER can have neither, and OTHER needs a title. "
					+ "404 when the crop or plot is not mine; 409 when the crop is finished.")
	ReminderResponse create(@Valid @RequestBody SaveReminderRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(userId(user), request);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change one of my open reminders",
			description = "When it repeats, the later ones follow the new time. 404 when it is not mine; 409 when it "
					+ "is done or removed.")
	ReminderResponse update(@PathVariable long id, @Valid @RequestBody SaveReminderRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.update(id, userId(user), request);
	}

	@PostMapping("/{id}/done")
	@Operation(summary = "Mark one of my reminders as done",
			description = "Adds the next one when it repeats. It does not record farm work. A second call changes "
					+ "nothing. 404 when it is not mine; 409 when it was removed.")
	FinishedReminderResponse finish(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.finish(id, userId(user));
	}

	@PostMapping("/{id}/skip")
	@Operation(summary = "Skip one time of a repeating reminder",
			description = "Adds the next one. 404 when it is not mine; 409 when it is not open or does not repeat.")
	FinishedReminderResponse skip(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.skip(id, userId(user));
	}

	@PostMapping("/{id}/reopen")
	@Operation(summary = "Undo marking a reminder as done",
			description = "404 when it is not mine; 409 when it was removed or repeats.")
	ReminderResponse reopen(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.reopen(id, userId(user));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Remove one of my open reminders",
			description = "Also stops its repeats. 404 when it is not mine; 409 when it is done.")
	void remove(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		this.service.remove(id, userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
