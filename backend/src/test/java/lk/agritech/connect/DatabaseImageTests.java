package lk.agritech.connect;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * The tests, the laptops and the servers use the same database image (infra/README.md,
 * "The database image"). Needs no Docker.
 */
class DatabaseImageTests {

	// Tests run with backend/ as the working directory
	private static final Path COMPOSE_FILES = Path.of("../infra/docker");

	@ParameterizedTest
	@ValueSource(strings = { "compose.local.yaml", "compose.staging.yaml", "compose.prod.yaml" })
	void everyComposeFileHasTheImageOfTheTests(String file) throws IOException {
		List<String> images = Files.readAllLines(COMPOSE_FILES.resolve(file))
			.stream()
			.map(String::strip)
			.filter((line) -> line.startsWith("image:") && line.contains("postgis"))
			.map((line) -> line.substring("image:".length()).strip())
			.toList();

		assertThat(images).singleElement()
			.extracting(DatabaseImageTests::withoutTag)
			.isEqualTo(TestcontainersConfiguration.DATABASE_IMAGE);
	}

	@Test
	void testcontainersAcceptsTheName() {
		assertThatNoException()
			.isThrownBy(() -> DockerImageName.parse(TestcontainersConfiguration.DATABASE_IMAGE).assertValid());
	}

	/** {@code name:tag@digest} becomes {@code name@digest}. */
	private static String withoutTag(String image) {
		return image.replaceFirst(":[^:@]+@", "@");
	}

}
