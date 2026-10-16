package lk.agritech.connect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Architecture guard for the modular monolith.
 * <p>
 * Fails the build when a module uses another module's {@code internal} package, uses a
 * module that is not in its {@code allowedDependencies}, or when modules form a cycle.
 */
class ModularityTests {

	static final ApplicationModules modules = ApplicationModules.of(AgritechConnectApplication.class);

	@Test
	void detectsApplicationModules() {
		assertThat(modules.stream()).as("application modules").isNotEmpty();
	}

	@Test
	void verifiesModuleBoundaries() {
		assertThatNoException().isThrownBy(modules::verify);
	}

	@Test
	void writesModuleDocumentation() {
		// Diagrams and module canvases are written to target/spring-modulith-docs
		assertThatNoException().isThrownBy(() -> new Documenter(modules).writeDocumentation());
	}

}
