package lk.agritech.connect.admin;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.finance.SaleIncomeTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The platform statistics (ATC-096): real tokens, the whole security filter chain and a
 * real database. Crops, farms and people are made up. Other tests may leave accounts, so
 * accounts are compared with the number before.
 */
@IntegrationTest
@AutoConfigureMockMvc
class StatisticsApiTests {

	private static final String PATH = "/api/admin/statistics";

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final LocalDate today = LocalDate.now(SRI_LANKA);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long farm;

	private long plot;

	private int beans;

	@BeforeEach
	void createFarm() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		this.farm = this.farms.farm(this.farmer, "Test Farm");
		this.plot = this.farms.plot(this.farm, "Test Field");
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
	}

	@AfterEach
	void deleteAll() {
		SaleIncomeTestData.deleteAll(this.jdbc);
		this.jdbc.update("delete from weather_alerts");
		this.jdbc.update("delete from order_status_history");
		this.jdbc.update("delete from orders");
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "DEALER", "OFFICER" })
	void onlyAdministratorsMayRead(String role) {
		assertThat(this.mvc.get().uri(PATH).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(exchange("", role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-7", "31", "36500" })
	void onlyThreePeriodsCanBeChosen(String days) {
		assertThat(exchange("?days=" + days, "ADMIN")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anEmptyMarketplaceHasZerosForEveryDay() {
		String json = read(7);

		assertThat(JsonPath.<Integer>read(json, "$.now.listings")).isZero();
		assertThat(JsonPath.<Integer>read(json, "$.now.openOrders")).isZero();
		assertThat(number(json, "$.now.openOrdersValue")).isZero();
		assertThat(number(json, "$.period.completedValue")).isZero();
		assertThat(JsonPath.<String>read(json, "$.period.from")).isEqualTo(this.today.minusDays(6).toString());
		assertThat(JsonPath.<String>read(json, "$.period.to")).isEqualTo(this.today.toString());
		assertThat(JsonPath.<List<Integer>>read(json, "$.period.newOrdersPerDay[*].orders")).hasSize(7).containsOnly(0);
	}

	@Test
	void theMonthIsTheUsualPeriod() {
		assertThat(exchange("", "ADMIN")).bodyJson().extractingPath("$.period.newOrdersPerDay.length()").isEqualTo(30);
	}

	@Test
	void countsAccountsThatCanBeUsedByRole() {
		String before = read(7);
		role(this.farmer, "FARMER");
		role(this.farmer, "BUYER");
		role(this.buyer, "BUYER");
		long suspended = this.farms.farmer();
		role(suspended, "BUYER");
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", suspended);

		String after = read(7);

		assertThat(added(before, after, "$.now.accounts.total")).isZero();
		assertThat(added(before, after, "$.now.accounts.byRole.FARMER")).isEqualTo(1);
		assertThat(added(before, after, "$.now.accounts.byRole.BUYER")).isEqualTo(2);
		assertThat(added(before, after, "$.now.accounts.byRole.OFFICER")).isZero();
	}

	@Test
	void countsWhatGrowsAndWhatIsForSale() {
		long growing = cycle("ACTIVE");
		long finished = cycle("COMPLETED");
		listing(growing, "ACTIVE");
		listing(finished, "PAUSED");

		String json = read(7);

		assertThat(JsonPath.<Integer>read(json, "$.now.growingCrops")).isEqualTo(1);
		assertThat(JsonPath.<Integer>read(json, "$.now.listings")).isEqualTo(1);
	}

	@Test
	void countsOnlyTheWeatherAlertsOfGrowingCrops() {
		long cycle = cycle("ACTIVE");
		alert(cycle, this.today, null, null);
		alert(cycle, this.today.plusDays(1), null, null);
		alert(cycle, this.today.minusDays(1), null, null);
		alert(cycle, this.today.plusDays(2), OffsetDateTime.now(), null);
		alert(cycle, this.today.plusDays(3), null, OffsetDateTime.now());
		// The farmer's alert page hides these two, so they do not count either
		alert(cycle("COMPLETED"), this.today, null, null);
		long removedPlot = this.farms.plot(this.farm, "Old Field");
		alert(cycle(removedPlot, "ACTIVE"), this.today, null, null);
		this.jdbc.update("update plots set archived_at = now() where id = ?", removedPlot);

		assertThat(JsonPath.<Integer>read(read(7), "$.now.weatherAlerts")).isEqualTo(2);
	}

	/** One for each crop and day: the farmer sees these two as one entry. */
	@Test
	void countsEachCropOnItsOwn() {
		long beansOnOnePlot = cycle("ACTIVE");
		long beansOnAnother = cycle(this.farms.plot(this.farm, "Second Field"), "ACTIVE");
		alert(beansOnOnePlot, this.today, null, null);
		alert(beansOnAnother, this.today, null, null);

		assertThat(JsonPath.<Integer>read(read(7), "$.now.weatherAlerts")).isEqualTo(2);
	}

	@Test
	void openAndCompletedValuesAreNeverMixed() {
		long listing = listing(cycle("ACTIVE"), "ACTIVE");
		order(listing, "OFFER_ACCEPTED", 1000, early(this.today), null);
		order(listing, "READY_FOR_COLLECTION", 200, early(this.today), null);
		order(listing, "COMPLETED", 30, early(this.today.minusDays(40)), early(this.today));
		order(listing, "COMPLETED", 4, early(this.today.minusDays(40)), early(this.today.minusDays(40)));
		long cancelled = order(listing, "CANCELLED", 5, early(this.today.minusDays(3)), null);
		this.jdbc.update("""
				insert into order_status_history (order_id, from_status, to_status, changed_by, changed_at)
				values (?, 'OFFER_ACCEPTED', 'CANCELLED', ?, ?)
				""", cancelled, this.buyer, early(this.today));

		String json = read(30);

		assertThat(JsonPath.<Integer>read(json, "$.now.openOrders")).isEqualTo(2);
		assertThat(number(json, "$.now.openOrdersValue")).isEqualByComparingTo("1200");
		assertThat(JsonPath.<Integer>read(json, "$.period.newOrders")).isEqualTo(3);
		assertThat(JsonPath.<Integer>read(json, "$.period.completedOrders")).isEqualTo(1);
		assertThat(number(json, "$.period.completedValue")).isEqualByComparingTo("30");
		assertThat(JsonPath.<Integer>read(json, "$.period.cancelledOrders")).isEqualTo(1);
	}

	@Test
	void aDayBeginsAtMidnightInSriLanka() {
		long listing = listing(cycle("ACTIVE"), "ACTIVE");
		LocalDate firstDay = this.today.minusDays(6);
		OffsetDateTime midnight = firstDay.atStartOfDay(SRI_LANKA).toOffsetDateTime();
		order(listing, "OFFER_ACCEPTED", 10, midnight, null);
		order(listing, "OFFER_ACCEPTED", 10, midnight.plusDays(1).minusSeconds(1), null);
		order(listing, "OFFER_ACCEPTED", 10, midnight.plusDays(1), null);
		order(listing, "OFFER_ACCEPTED", 10, midnight.minusSeconds(1), null);

		String json = read(7);

		assertThat(JsonPath.<String>read(json, "$.period.newOrdersPerDay[0].day")).isEqualTo(firstDay.toString());
		assertThat(JsonPath.<List<Integer>>read(json, "$.period.newOrdersPerDay[*].orders")).containsExactly(2, 1, 0, 0,
				0, 0, 0);
		assertThat(JsonPath.<Integer>read(json, "$.period.newOrders")).isEqualTo(3);
	}

	@Test
	void theAnswerNamesNobody() {
		order(listing(cycle("ACTIVE"), "ACTIVE"), "OFFER_ACCEPTED", 10, early(this.today), null);

		assertThat(read(7)).doesNotContain("Test Farmer", "example.com", "Test Farm", "Test Field");
	}

	private static OffsetDateTime early(LocalDate day) {
		return day.atTime(0, 5).atZone(SRI_LANKA).toOffsetDateTime();
	}

	private static int added(String before, String after, String path) {
		return JsonPath.<Integer>read(after, path) - JsonPath.<Integer>read(before, path);
	}

	private static BigDecimal number(String json, String path) {
		return new BigDecimal(JsonPath.read(json, path).toString());
	}

	private void role(long userId, String role) {
		this.jdbc.update("insert into user_roles (user_id, role_id) select ?, id from roles where code = ?", userId,
				role);
	}

	private long cycle(String status) {
		return cycle(this.plot, status);
	}

	private long cycle(long plotId, String status) {
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date, status)
				values (?, ?, date '2026-12-01', date '2027-03-01', ?) returning id
				""", Long.class, plotId, this.beans, status);
	}

	private long listing(long cycle, String status) {
		return this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, ?) returning id
				""", Long.class, this.farmer, cycle, this.beans, status);
	}

	/** An order of 1 kg, so the price is the total. */
	private long order(long listing, String status, int total, OffsetDateTime createdAt, OffsetDateTime completedAt) {
		long offer = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, ?, 1, ?, timestamptz '2099-01-31 18:29:59Z', 'ACCEPTED') returning id
				""", Long.class, listing, this.buyer, total, total);
		return this.jdbc.queryForObject("""
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr, status, created_at, completed_at, final_quantity,
				                    final_quantity_by)
				values (?, ?, ?, ?, 1, 5, ?, ?, ?, ?, ?, ?, ?) returning id
				""", Long.class, offer, listing, this.farmer, this.buyer, total, total, status, createdAt, completedAt,
				(completedAt != null) ? 1 : null, (completedAt != null) ? this.buyer : null);
	}

	private void alert(long cycle, LocalDate day, OffsetDateTime withdrawnAt, OffsetDateTime dismissedAt) {
		this.jdbc.update("""
				insert into weather_alerts (plot_id, crop_cycle_id, rule_id, forecast_date, forecast_value,
				                            forecast_fetched_at, withdrawn_at, dismissed_at)
				select c.plot_id, c.id, (select min(id) from weather_alert_rules where is_active), ?, 60, now(), ?, ?
				from crop_cycles c where c.id = ?
				""", day, withdrawnAt, dismissedAt, cycle);
	}

	private String read(int days) {
		MvcTestResult result = exchange("?days=" + days, "ADMIN");
		assertThat(result).hasStatusOk();
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

	private MvcTestResult exchange(String query, String role) {
		String token = this.issuer.issue(this.farmer, Set.of(role)).value();
		return this.mvc.get().uri(PATH + query).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
