package lk.agritech.connect.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.HashMap;
import java.util.Map;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Checks the district list from the migration {@code shared_create_districts}: all 25
 * districts, in the right provinces, readable by the application user.
 */
@IntegrationTest
class DistrictsSeedTests {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void has25DistrictsInTheNineProvinces() {
		Map<String, Integer> perProvince = new HashMap<>();
		this.jdbc.query("select province, count(*) as districts from districts group by province", (row) -> {
			perProvince.put(row.getString("province"), row.getInt("districts"));
		});

		assertThat(perProvince).containsOnly(entry("Western", 3), entry("Central", 3), entry("Southern", 3),
				entry("Northern", 5), entry("Eastern", 3), entry("North Western", 2), entry("North Central", 2),
				entry("Uva", 2), entry("Sabaragamuwa", 2));
	}

	@Test
	void idsAreFixedFromOneTo25() {
		assertThat(name(1)).isEqualTo("Colombo");
		assertThat(name(4)).isEqualTo("Kandy");
		assertThat(name(10)).isEqualTo("Jaffna");
		assertThat(name(25)).isEqualTo("Kegalle");
		assertThat(this.jdbc.queryForObject("select min(id) || '-' || max(id) from districts", String.class))
			.isEqualTo("1-25");
	}

	@Test
	void everyDistrictHasAnEnglishAndASinhalaName() {
		Integer blank = this.jdbc.queryForObject(
				"select count(*) from districts where trim(name_en) = '' or trim(name_si) = ''", Integer.class);

		assertThat(blank).isZero();
	}

	@Test
	void tamilNamesAreEitherMissingOrFilledIn() {
		// NULL means "not checked yet", and screens show English with a label.
		// An empty string is not allowed: it would look like a real name.
		Integer emptyTamil = this.jdbc.queryForObject("select count(*) from districts where trim(name_ta) = ''",
				Integer.class);

		assertThat(emptyTamil).isZero();
	}

	private String name(int id) {
		return this.jdbc.queryForObject("select name_en from districts where id = ?", String.class, id);
	}

}
