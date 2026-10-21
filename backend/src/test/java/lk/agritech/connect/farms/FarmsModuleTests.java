package lk.agritech.connect.farms;

import static org.assertj.core.api.Assertions.assertThat;

import lk.agritech.connect.ModuleTest;
import lk.agritech.connect.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Example of a module test, and a check that the test containers work from inside a
 * module package. Add the farms tests (ATC-010 to ATC-015) next to this class.
 */
@ModuleTest
class FarmsModuleTests {

	@Test
	void startsWithTheTestDatabaseAsAppUser(@Autowired JdbcTemplate jdbc) {
		assertThat(jdbc.queryForObject("select current_user", String.class))
			.isEqualTo(TestcontainersConfiguration.APP_USER);
	}

}
