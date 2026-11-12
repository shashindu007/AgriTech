package lk.agritech.connect.prices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.LocalDate;
import java.util.List;

import lk.agritech.connect.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Checks the migrations for units, crops and reference prices: the seed rows are there,
 * and the database itself refuses bad or repeated prices.
 */
@IntegrationTest
class ReferencePriceTablesTests {

	private static final LocalDate REPORT_DATE = LocalDate.of(2026, 11, 10);

	@Autowired
	private JdbcTemplate jdbc;

	private PriceTestData data;

	private int beans;

	private int market;

	private long report;

	@BeforeEach
	void createTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.data.deleteAll();
		this.beans = this.data.crop("Beans");
		this.market = this.data.market("Dambulla DEC");
		this.report = this.data.priceImport(REPORT_DATE);
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void hasTheNineUnitsWithFixedIds() {
		List<String> codes = this.jdbc.queryForList("select code from units order by id", String.class);

		assertThat(codes).containsExactly("ACRE", "HECTARE", "PERCH", "SQ_M", "KG", "G", "TONNE", "L", "PIECE");
		assertThat(this.jdbc.queryForObject("select id from units where code = 'KG'", Short.class))
			.isEqualTo(PriceTestData.KG);
	}

	@Test
	void hasTheTwoPriceSources() {
		List<String> codes = this.jdbc.queryForList("select code from price_sources order by id", String.class);

		assertThat(codes).containsExactly("HARTI", "ADMIN_MANUAL");
	}

	@Test
	void theSamePriceCannotBeLoadedTwice() {
		this.data.price(this.beans, null, this.market, this.report, "WHOLESALE", REPORT_DATE, null, null, "380.00");

		// Same crop, no variety, same market, type, date and source: must be refused
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.data.price(this.beans,
				null, this.market, this.report, "WHOLESALE", REPORT_DATE, null, null, "390.00"));
	}

	@Test
	void anotherPriceTypeOnTheSameDayIsAllowed() {
		this.data.price(this.beans, null, this.market, this.report, "WHOLESALE", REPORT_DATE, null, null, "380.00");
		this.data.price(this.beans, null, this.market, this.report, "RETAIL", REPORT_DATE, null, null, "450.00");

		assertThat(this.jdbc.queryForObject("select count(*) from market_prices", Integer.class)).isEqualTo(2);
	}

	@Test
	void lowestPriceCannotBeAboveHighestPrice() {
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.data.price(this.beans,
				null, this.market, this.report, "WHOLESALE", REPORT_DATE, "400.00", "300.00", null));
	}

	@Test
	void aPriceNeedsAtLeastOneAmount() {
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.data.price(this.beans,
				null, this.market, this.report, "WHOLESALE", REPORT_DATE, null, null, null));
	}

	@Test
	void unknownPriceTypeIsRefused() {
		// Asking prices and offers belong to the marketplace, never to reference prices
		assertThatExceptionOfType(DataIntegrityViolationException.class).isThrownBy(() -> this.data.price(this.beans,
				null, this.market, this.report, "OFFER", REPORT_DATE, null, null, "380.00"));
	}

}
