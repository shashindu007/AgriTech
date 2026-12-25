package lk.agritech.connect.crops;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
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
 * The farm calendar (ATC-024): real tokens, the whole security filter chain and a real
 * database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class TimelineApiTests {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private static final LocalDate TODAY = LocalDate.now(SRI_LANKA);

	/** 40 days before and after today. */
	private static final String DAYS = "from=" + TODAY.minusDays(40) + "&to=" + TODAY.plusDays(40);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long plot;

	private long beans;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		this.plot = this.farms.plot(this.farms.farm(this.me, "Hill Farm"), "North Field");
		this.beans = cycle(this.plot, "Test Beans", TODAY.minusDays(20), TODAY.plusDays(30));
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from farm_reminders");
		this.jdbc.update("delete from input_usages");
		this.jdbc.update("delete from expenses");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from farm_activities");
		this.jdbc.update("delete from crop_stage_changes");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri("/api/crops/timeline?" + DAYS).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveACalendar(String role) {
		assertThat(send(DAYS, this.me, role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void everyKindIsInDateOrder() {
		reminder(this.beans, this.plot, "OPEN", at(TODAY.plusDays(5), 8));
		harvest(this.beans, TODAY.minusDays(2));
		expense(this.beans, TODAY.minusDays(3));
		stage(this.beans, "GROWING", at(TODAY.minusDays(10), 9));
		activity(this.beans, "WEEDING", TODAY.minusDays(4));

		assertThat(kinds(DAYS)).containsExactly("PLANTING_DATE", "STAGE_CHANGE", "ACTIVITY", "EXPENSE", "HARVEST",
				"REMINDER", "EXPECTED_HARVEST");
		List<String> dates = read(DAYS, "$.items[*].date");
		assertThat(dates).isSorted().first().isEqualTo(TODAY.minusDays(20).toString());
	}

	@Test
	void anEntryHasItsWholeRecord() {
		this.jdbc.update(
				"""
						insert into farm_activities (crop_cycle_id, activity_type, activity_date, water_amount, water_unit_id, notes)
						values (?, 'WATERING', ?, 120, 8, 'By hand')
						""",
				this.beans, TODAY.minusDays(1));
		harvest(this.beans, TODAY);

		MvcTestResult result = send(DAYS + "&cropCycleId=" + this.beans, this.me, "FARMER");
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[0].cycle.plotName").isEqualTo("North Field");
		assertThat(result).bodyJson().extractingPath("$.items[1].crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.items[1].plotName").isEqualTo("North Field");
		assertThat(result).bodyJson().extractingPath("$.items[1].cropCycleId").isEqualTo((int) this.beans);
		assertThat(result).bodyJson().extractingPath("$.items[1].activity.waterUnit.nameEn").isEqualTo("Litre");
		assertThat(result).bodyJson().extractingPath("$.items[1].activity.notes").isEqualTo("By hand");
		assertThat(result).bodyJson().extractingPath("$.items[1].harvest").isNull();
		assertThat(result).bodyJson().extractingPath("$.items[2].harvest.quantity").isEqualTo(60.0);
	}

	@Test
	void onOneDayTheEntriesWithATimeComeLastByTime() {
		LocalDate day = TODAY.plusDays(3);
		this.jdbc.update("update crop_cycles set expected_harvest_date = ?", day);
		reminder(this.beans, this.plot, "OPEN", at(day, 16));
		reminder(this.beans, this.plot, "OPEN", at(day, 7));

		List<String> times = read("from=" + day + "&to=" + day, "$.items[*].time");
		assertThat(kinds("from=" + day + "&to=" + day)).containsExactly("EXPECTED_HARVEST", "REMINDER", "REMINDER");
		assertThat(times).containsExactly(null, at(day, 7).toString(), at(day, 16).toString());
	}

	@Test
	void theDayIsTheDayInSriLanka() {
		LocalDate day = TODAY.minusDays(5);
		// Half past midnight in Sri Lanka is still the day before in UTC
		stage(this.beans, "GROWING", at(day, 0).plus(Duration.ofMinutes(30)));
		reminder(this.beans, this.plot, "DONE", at(day, 0).plus(Duration.ofMinutes(30)));

		assertThat(kinds("from=" + day + "&to=" + day)).containsExactly("STAGE_CHANGE", "REMINDER");
		assertThat(this.<String>read("from=" + day + "&to=" + day, "$.items[*].date")).containsOnly(day.toString());
		LocalDate before = day.minusDays(1);
		assertThat(kinds("from=" + before + "&to=" + before)).isEmpty();
	}

	@Test
	void theFirstAndLastDayAreIncluded() {
		activity(this.beans, "WEEDING", TODAY.minusDays(9));
		activity(this.beans, "PRUNING", TODAY.minusDays(8));
		activity(this.beans, "SPRAYING", TODAY.minusDays(7));
		activity(this.beans, "OTHER", TODAY.minusDays(6));

		assertThat(this.<String>read("from=" + TODAY.minusDays(8) + "&to=" + TODAY.minusDays(7),
				"$.items[*].activity.activityType"))
			.containsExactly("PRUNING", "SPRAYING");
	}

	@Test
	void twoCropsOnOnePlotAreNotMixedUp() {
		long chili = cycle(this.plot, "Test Chili", TODAY.minusDays(15), TODAY.plusDays(35));
		activity(this.beans, "WEEDING", TODAY.minusDays(1));
		activity(chili, "PRUNING", TODAY.minusDays(1));

		assertThat(this.<String>read(DAYS, "$.items[?(@.kind == 'ACTIVITY')].crop.nameEn"))
			.containsExactlyInAnyOrder("Test Beans", "Test Chili");
		assertThat(this.<String>read(DAYS + "&cropCycleId=" + chili, "$.items[*].crop.nameEn"))
			.containsOnly("Test Chili")
			.hasSize(3);
	}

	@Test
	void aReminderForAPlotIsThereOnceAndForEachGrowingCropOfThePlot() {
		long chili = cycle(this.plot, "Test Chili", TODAY.minusDays(15), TODAY.plusDays(35));
		long otherPlot = this.farms.plot(this.farms.farm(this.me, "Low Farm"), "South Field");
		long rice = cycle(otherPlot, "Test Rice", TODAY.minusDays(15), TODAY.plusDays(35));
		reminder(null, this.plot, "OPEN", at(TODAY.plusDays(2), 8));

		assertThat(reminders(DAYS)).hasSize(1);
		assertThat(reminders(DAYS + "&cropCycleId=" + this.beans)).hasSize(1);
		assertThat(reminders(DAYS + "&cropCycleId=" + chili)).hasSize(1);
		assertThat(reminders(DAYS + "&cropCycleId=" + rice)).isEmpty();
		MvcTestResult result = send(DAYS + "&cropCycleId=" + chili, this.me, "FARMER");
		assertThat(result).bodyJson().extractingPath("$.items[1].plotName").isEqualTo("North Field");
		assertThat(result).bodyJson().extractingPath("$.items[1].cropCycleId").isNull();
	}

	@Test
	void aFinishedCropHasItsOwnPastButNoPlans() {
		this.jdbc.update("update crop_cycles set status = 'COMPLETED', current_stage = 'COMPLETED'");
		activity(this.beans, "WEEDING", TODAY.minusDays(1));
		reminder(null, this.plot, "OPEN", at(TODAY.plusDays(2), 8));

		assertThat(kinds(DAYS + "&cropCycleId=" + this.beans)).containsExactly("PLANTING_DATE", "ACTIVITY");
		assertThat(reminders(DAYS)).hasSize(1);
	}

	@Test
	void aCropOnARemovedPlotIsNotInTheCalendar() {
		activity(this.beans, "WEEDING", TODAY.minusDays(1));
		this.jdbc.update("update plots set archived_at = now() where id = ?", this.plot);

		assertThat(send(DAYS + "&cropCycleId=" + this.beans, this.me, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.<Integer>read(DAYS, "$.items[*].cropCycleId")).doesNotContain((int) this.beans);
	}

	@Test
	void aReminderWithoutAPlaceIsOnlyInTheWholeFarm() {
		this.jdbc.update("""
				insert into farm_reminders (farmer_id, reminder_type, title, due_at) values (?, 'OTHER', 'Buy seeds', ?)
				""", this.me, at(TODAY.plusDays(1), 8).atOffset(ZoneOffset.UTC));

		assertThat(reminders(DAYS)).hasSize(1);
		assertThat(reminders(DAYS + "&cropCycleId=" + this.beans)).isEmpty();
	}

	@Test
	void lateRemindersOfAnyDayAreIncluded() {
		Instant longAgo = at(TODAY.minusDays(200), 8);
		reminder(this.beans, this.plot, "OPEN", longAgo);
		Instant yesterday = at(TODAY.minusDays(1), 8);
		reminder(this.beans, this.plot, "OPEN", yesterday);
		reminder(this.beans, this.plot, "DONE", at(TODAY.minusDays(3), 8));
		reminder(this.beans, this.plot, "DISMISSED", at(TODAY.minusDays(2), 8));
		reminder(this.beans, this.plot, "OPEN", at(TODAY.plusDays(2), 8));

		assertThat(this.<String>read(DAYS, "$.late[*].time")).containsExactly(longAgo.toString(), yesterday.toString());
		assertThat(this.<String>read(DAYS, "$.items[?(@.kind == 'REMINDER')].reminder.status")).containsExactly("DONE",
				"OPEN", "OPEN");
		// Also when other days are asked for
		LocalDate later = TODAY.plusDays(60);
		assertThat(this.<String>read("from=" + later + "&to=" + later, "$.late[*].time")).hasSize(2);
		assertThat(kinds("from=" + later + "&to=" + later)).isEmpty();
	}

	@Test
	void theCostOfFertilizerIsOnlyWithTheWork() {
		long work = activity(this.beans, "FERTILIZING", TODAY.minusDays(1));
		long cost = this.jdbc.queryForObject("""
				insert into expenses (crop_cycle_id, activity_id, category, amount_lkr, expense_date)
				values (?, ?, 'FERTILIZER', 1500, ?) returning id
				""", Long.class, this.beans, work, TODAY.minusDays(1));
		this.jdbc.update("""
				insert into input_usages (activity_id, input_type, product_name, quantity, unit_id, expense_id)
				values (?, 'FERTILIZER', 'Urea', 25, 5, ?)
				""", work, cost);
		expense(this.beans, TODAY.minusDays(1));

		MvcTestResult result = send("from=" + TODAY.minusDays(1) + "&to=" + TODAY, this.me, "FARMER");
		assertThat(kinds("from=" + TODAY.minusDays(1) + "&to=" + TODAY)).containsExactly("ACTIVITY", "EXPENSE");
		assertThat(result).bodyJson().extractingPath("$.items[0].activity.fertilizer.costLkr").isEqualTo(1500.0);
		assertThat(result).bodyJson().extractingPath("$.items[1].expense.category").isEqualTo("LABOUR");
	}

	@Test
	void nothingOfSomeoneElseIsShown() {
		long someoneElse = this.farms.farmer();
		activity(this.beans, "WEEDING", TODAY.minusDays(1));
		reminder(this.beans, this.plot, "OPEN", at(TODAY.minusDays(1), 8));

		MvcTestResult empty = send(DAYS, someoneElse, "FARMER");
		assertThat(empty).hasStatusOk();
		assertThat(empty).bodyJson().extractingPath("$.items").isEqualTo(List.of());
		assertThat(empty).bodyJson().extractingPath("$.late").isEqualTo(List.of());
		assertThat(send(DAYS + "&cropCycleId=" + this.beans, someoneElse, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(DAYS + "&cropCycleId=999999999", this.me, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "from=2026-12-01", "from=2026-12-02&to=2026-12-01", "from=2026-01-01&to=2026-12-31",
			"from=2026-13-01&to=2026-12-31", "from=%2B12026-01-01&to=%2B12026-01-02",
			"from=2026-12-01&to=2026-12-31&cropCycleId=0", "from=2026-12-01&to=2026-12-31&cropCycleId=abc" })
	void wrongValuesAre400(String query) {
		assertThat(send(query, this.me, "FARMER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private List<String> kinds(String query) {
		return read(query, "$.items[*].kind");
	}

	private List<Integer> reminders(String query) {
		return read(query, "$.items[?(@.kind == 'REMINDER')].reminder.id");
	}

	private <T> List<T> read(String query, String path) {
		MvcTestResult result = send(query, this.me, "FARMER");
		assertThat(result).hasStatusOk();
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), path);
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private MvcTestResult send(String query, long userId, String role) {
		// A ready URI, so %2B is not encoded again
		return this.mvc.get()
			.uri(URI.create("/api/crops/timeline?" + query))
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value())
			.exchange();
	}

	private static Instant at(LocalDate day, int hour) {
		return day.atTime(LocalTime.of(hour, 0)).atZone(SRI_LANKA).toInstant().truncatedTo(ChronoUnit.SECONDS);
	}

	private long cycle(long plotId, String crop, LocalDate planting, LocalDate harvest) {
		return this.jdbc.queryForObject("""
				with crop as (insert into crops (name_en, category) values (?, 'VEGETABLE') returning id)
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select ?, id, ?, ? from crop returning id
				""", Long.class, crop, plotId, planting, harvest);
	}

	private void stage(long cycleId, String stage, Instant changedAt) {
		this.jdbc.update(
				"insert into crop_stage_changes (crop_cycle_id, stage, changed_at, changed_by) values (?, ?, ?, ?)",
				cycleId, stage, utc(changedAt), this.me);
	}

	private long activity(long cycleId, String type, LocalDate day) {
		return this.jdbc.queryForObject(
				"insert into farm_activities (crop_cycle_id, activity_type, activity_date) values (?, ?, ?) returning id",
				Long.class, cycleId, type, day);
	}

	private void expense(long cycleId, LocalDate day) {
		this.jdbc.update(
				"insert into expenses (crop_cycle_id, category, amount_lkr, expense_date) values (?, 'LABOUR', 900, ?)",
				cycleId, day);
	}

	private void harvest(long cycleId, LocalDate day) {
		this.jdbc.update(
				"insert into harvests (crop_cycle_id, harvest_date, quantity, quantity_kg, unit_id) values (?, ?, 60, 60, 5)",
				cycleId, day);
	}

	private void reminder(Long cycleId, long plotId, String status, Instant dueAt) {
		this.jdbc.update("""
				insert into farm_reminders (farmer_id, crop_cycle_id, plot_id, reminder_type, due_at, status)
				values (?, ?, ?, 'WATERING', ?, ?)
				""", this.me, cycleId, plotId, utc(dueAt), status);
	}

	private static OffsetDateTime utc(Instant moment) {
		return moment.atOffset(ZoneOffset.UTC);
	}

}
