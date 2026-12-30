package lk.agritech.connect.shared.storage;

import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Shows files of {@link LocalFileStorage}, on a laptop and in tests. Open without a
 * token, because an {@code <img>} cannot send one: the signature in the link is the
 * check, the same as for R2. With R2 it always answers 404.
 */
@RestController
@Hidden
class LocalFileController {

	private final FileStorage storage;

	LocalFileController(FileStorage storage) {
		this.storage = storage;
	}

	@GetMapping(LocalFileStorage.CONTENT_PATH + "{key}")
	ResponseEntity<byte[]> content(@PathVariable String key, @RequestParam long expires,
			@RequestParam @Size(max = 100) String signature) {
		if (this.storage instanceof LocalFileStorage local) {
			return local.read(key, expires, signature)
				.map((content) -> ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(content))
				.orElseThrow(() -> new NotFoundException("File"));
		}
		throw new NotFoundException("File");
	}

}
