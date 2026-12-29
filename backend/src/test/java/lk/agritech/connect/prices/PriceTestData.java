package lk.agritech.connect.prices;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.jdbc.core.JdbcTemplate;

import static org.awaitility.Awaitility.await;

/**
 * Adds made-up test rows for the price tables and removes them again. Only for tests:
 * real crops, markets and prices are never invented (docs/rules/README.md).
 */
class PriceTestData {

	static final short HARTI = 1;

	static final short KG = 5;

	static final short MATALE = 5;

	private static final String CHECKS_ON_THEIR_WAY = """
			select count(*) from event_publication
			where listener_id like '%PriceAlertListener%' and completion_date is null
			""";

	private final JdbcTemplate jdbc;

	PriceTestData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	int crop(String nameEn) {
		return this.jdbc.queryForObject("insert into crops (name_en, category) values (?, 'VEGETABLE') returning id",
				Integer.class, nameEn);
	}

	int variety(int cropId, String name) {
		return this.jdbc.queryForObject("insert into crop_varieties (crop_id, name) values (?, ?) returning id",
				Integer.class, cropId, name);
	}

	int market(String name) {
		return this.jdbc.queryForObject(
				"insert into markets (name, district_id, market_type) values (?, ?, 'ECONOMIC_CENTRE') returning id",
				Integer.class, name, MATALE);
	}

	long priceImport(LocalDate reportDate) {
		return this.jdbc.queryForObject("insert into price_imports (source_id, report_date, method, status) "
				+ "values (?, ?, 'MANUAL', 'SUCCEEDED') returning id", Long.class, HARTI, reportDate);
	}

	/** Adds one price and returns its ID. {@code varietyId} may be {@code null}. */
	long price(int cropId, Integer varietyId, int marketId, long importId, String priceType, LocalDate reportDate,
			String min, String max, String avg) {
		return this.jdbc.queryForObject("""
				insert into market_prices (crop_id, variety_id, market_id, source_id, import_id, price_type, unit_id,
				                           price_min_lkr, price_max_lkr, price_avg_lkr, report_date)
				values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) returning id
				""", Long.class, cropId, varietyId, marketId, HARTI, importId, priceType, KG, decimal(min),
				decimal(max), decimal(avg), reportDate);
	}

	/** Sets when a price was last saved, so tests do not depend on the clock. */
	void savedAt(long priceId, Instant when) {
		this.jdbc.update("update market_prices set updated_at = ? where id = ?", Timestamp.from(when), priceId);
	}

	/** Deactivates a crop, as an administrator can (ATC-098). */
	void deactivateCrop(String nameEn) {
		this.jdbc.update("update crops set is_active = false where name_en = ?", nameEn);
	}

	void deactivateVariety(String name) {
		this.jdbc.update("update crop_varieties set is_active = false where name = ?", name);
	}

	/** Units are seed rows: {@link #deleteAll} makes them active again. */
	void deactivateUnit(String code) {
		this.jdbc.update("update units set is_active = false where code = ?", code);
	}

	/** New prices are compared with the alerts a moment later, in the background. */
	void waitForAlertChecks() {
		await().atMost(Duration.ofSeconds(10))
			.until(() -> this.jdbc.queryForObject(CHECKS_ON_THEIR_WAY, Integer.class) == 0);
	}

	/**
	 * Removes every row the tests added, children first. Seed rows are kept, and active
	 * again.
	 */
	void deleteAll() {
		this.jdbc.update("delete from price_alerts");
		this.jdbc.update("delete from market_prices");
		this.jdbc.update("delete from price_imports");
		this.jdbc.update("delete from markets");
		this.jdbc.update("delete from crop_varieties");
		this.jdbc.update("delete from crops");
		this.jdbc.update("update units set is_active = true where not is_active");
	}

	private static BigDecimal decimal(String value) {
		return (value != null) ? new BigDecimal(value) : null;
	}

}
