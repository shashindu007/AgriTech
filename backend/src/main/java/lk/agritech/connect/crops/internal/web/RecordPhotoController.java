package lk.agritech.connect.crops.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.crops.internal.service.RecordPhotoService;
import lk.agritech.connect.crops.internal.web.dto.AddPhotoRequest;
import lk.agritech.connect.crops.internal.web.dto.RecordPhotoResponse;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The photos of a farmer's own crop cycles and their records (ATC-023). Only farmers may
 * call it; a cycle of someone else is a 404.
 */
@RestController
@RequestMapping("/api/crops/crop-cycles/{cycleId}/photos")
@Tag(name = "crops")
@PreAuthorize("hasRole('FARMER')")
class RecordPhotoController {

	private final RecordPhotoService service;

	RecordPhotoController(RecordPhotoService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "The photos of one of my crop cycles",
			description = "Of the crop itself, its farm work and its harvests, the oldest first. 404 when the cycle "
					+ "is not mine.")
	List<RecordPhotoResponse> list(@PathVariable long cycleId, @AuthenticationPrincipal Jwt user) {
		return this.service.list(cycleId, userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Add a photo to one of my crop cycles",
			description = "Upload it first as a CROP_PHOTO. At most 3 for the crop itself, for each piece of work and "
					+ "for each harvest. 404 when the cycle is not mine, or the work or harvest is not of this "
					+ "cycle; 409 when the cycle is finished or the record has 3 photos; 400 VALIDATION_FAILED when "
					+ "the photo is not mine or is used already.")
	RecordPhotoResponse add(@PathVariable long cycleId, @Valid @RequestBody AddPhotoRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.add(cycleId, userId(user), request);
	}

	@DeleteMapping("/{photoId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Take a photo off one of my crop cycles",
			description = "Then delete the file with DELETE /api/shared/files/{id}. 404 when the cycle is not mine or "
					+ "has no such photo; 409 when the cycle is finished.")
	void remove(@PathVariable long cycleId, @PathVariable long photoId, @AuthenticationPrincipal Jwt user) {
		this.service.remove(cycleId, photoId, userId(user));
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
