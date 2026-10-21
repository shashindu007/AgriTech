package lk.agritech.connect;

import java.nio.file.Path;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/**
 * Throw-away PostGIS and Valkey containers for tests and for
 * {@code ./mvnw spring-boot:test-run}.
 * <p>
 * The database is set up exactly like {@code infra/docker/compose.local.yaml}: the same
 * init script creates {@code agritech_migrator} (used by Flyway) and {@code agritech_app}
 * (used by the application), so tests run with the real permissions.
 * <p>
 * Public so tests in every module can use it. Most tests do not import it directly but
 * use {@link IntegrationTest} or {@link ModuleTest}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	public static final String MIGRATOR_USER = "agritech_migrator";

	public static final String APP_USER = "agritech_app";

	private static final String MIGRATOR_PASSWORD = "test-migrator-password";

	private static final String APP_PASSWORD = "test-app-password";

	// Tests run with backend/ as the working directory
	private static final Path ROLES_INIT_SCRIPT = Path.of("../infra/docker/postgres/init/01-roles-and-schema.sh");

	private static final int EXECUTABLE = 0755;

	@Bean
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(
				DockerImageName.parse("postgis/postgis:17-3.5").asCompatibleSubstituteFor("postgres"))
			.withDatabaseName("agritech")
			.withEnv("AGRITECH_MIGRATOR_PASSWORD", MIGRATOR_PASSWORD)
			.withEnv("AGRITECH_APP_PASSWORD", APP_PASSWORD)
			.withCopyFileToContainer(MountableFile.forHostPath(ROLES_INIT_SCRIPT, EXECUTABLE),
					"/docker-entrypoint-initdb.d/01-roles-and-schema.sh");
	}

	/**
	 * Not {@code @ServiceConnection}: that would connect as the Postgres superuser. The
	 * application uses the app user, Flyway the migration user, as in production.
	 */
	@Bean
	DynamicPropertyRegistrar postgresProperties(PostgreSQLContainer postgres) {
		return registry -> {
			registry.add("spring.datasource.url", postgres::getJdbcUrl);
			registry.add("spring.datasource.username", () -> APP_USER);
			registry.add("spring.datasource.password", () -> APP_PASSWORD);
			registry.add("spring.flyway.user", () -> MIGRATOR_USER);
			registry.add("spring.flyway.password", () -> MIGRATOR_PASSWORD);
		};
	}

	@Bean
	@ServiceConnection(name = "redis")
	GenericContainer<?> redisContainer() {
		return new GenericContainer<>(DockerImageName.parse("valkey/valkey:8")).withExposedPorts(6379);
	}

}
