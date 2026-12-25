package lk.agritech.connect.shared.storage;

import java.io.IOException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Uploading, seeing and removing one's own files (ATC-101). Any signed-in user may do it,
 * also a dealer who still waits for approval.
 */
@RestController
@RequestMapping("/api/shared/files")
@PreAuthorize("isAuthenticated()")
@Tag(name = "shared")
class FileController {

	private final FileService service;

	FileController(FileService service) {
		this.service = service;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(operationId = "uploadFile", summary = "Upload a photo",
			description = "JPEG or PNG, at most 5 MB. It is saved as a new JPEG without the place where it was taken. "
					+ "413 FILE_TOO_LARGE, 400 FILE_TYPE_NOT_ALLOWED or 400 FILE_UNREADABLE when it cannot be used; "
					+ "429 TOO_MANY_REQUESTS after many uploads in a day.")
	FileUploadedResponse upload(@Parameter(description = "The photo.") @RequestPart("file") MultipartFile file,
			@Parameter(description = "What the photo is for.") @RequestParam FilePurpose purpose,
			@AuthenticationPrincipal Jwt user) throws IOException {
		return new FileUploadedResponse(this.service.upload(userId(user), purpose, file.getBytes()));
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get a link to one of my files",
			description = "The link works for a few minutes. Administrators can open every file. 404 when the file is "
					+ "someone else's.")
	FileLink link(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		return this.service.linkFor(id, userId(user), user.getClaimAsStringList("roles").contains("ADMIN"));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Remove one of my files",
			description = "For a photo that was uploaded and then not used. 409 when a record uses it.")
	void delete(@PathVariable long id, @AuthenticationPrincipal Jwt user) {
		this.service.delete(id, userId(user));
	}

	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
