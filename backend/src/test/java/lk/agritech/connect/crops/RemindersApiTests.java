package lk.agritech.connect.crops;

import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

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
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A farmer's task reminders (ATC-036): real tokens, the whole security filter chain and a
 * real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class RemindersApiTests {

	private static final String REMINDERS = "/api/crops/reminders";

	private static final Instant TOMORROW = Instant.now().plus(Duration.ofDays(1)).truncatedTo(ChronoUnit.MINUTES);

	private static final String EVERY_3_DAYS = ", \"repeatEveryDays\": 3";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long myPlot;

	private long myCycle;

	private long someoneElse;

	private long theirPlot;

	private long theirCycle;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		this.me = this.farms.farmer();
		this.myPlot = this.farms.plot(this.farms.farm(this.me, "Hill Farm"), "North Field");
		this.myCycle = cycle(this.myPlot, beans);
		this.someoneElse = this.farms.farmer();
		this.theirPlot = this.farms.plot(this.farms.farm(this.someoneElse, "Other Farm"), "Other Field");
		this.theirCycle = cycle(this.theirPlot, beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from farm_reminders");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(REMINDERS).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveReminders(String role) {
		assertThat(send(HttpMethod.GET, "", null, this.me, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, "", forCrop(""), this.me, role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aReminderForACropAlsoHasItsPlot() {
		MvcTestResult result = create(forCrop(EVERY_3_DAYS + ", \"repeatUntil\": \"" + day(30) + "\""));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.reminderType").isEqualTo("WATERING");
		assertThat(result).bodyJson().extractingPath("$.title").isNull();
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.plotName").isEqualTo("North Field");
		// Kandy, for the weather forecast beside the task (ATC-037)
		assertThat(result).bodyJson().extractingPath("$.districtId").isEqualTo(4);
		assertThat(result).bodyJson().extractingPath("$.placeInUse").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.dueAt").isEqualTo(TOMORROW.toString());
		assertThat(result).bodyJson().extractingPath("$.repeatEveryDays").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.repeatUntil").isEqualTo(day(30).toString());
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("OPEN");
	}

	@Test
	void aReminderCanBeForAPlotOrForNoPlaceAtAll() {
		assertThat(create(json("PLANTING", TOMORROW, ", \"plotId\": " + this.myPlot))).hasStatus(HttpStatus.CREATED)
			.bodyJson()
			.extractingPath("$.plotName")
			.isEqualTo("North Field");
		MvcTestResult noPlace = create(json("OTHER", TOMORROW, ", \"title\": \"  Buy seeds  \""));
		assertThat(noPlace).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.title").isEqualTo("Buy seeds");
		assertThat(noPlace).bodyJson().extractingPath("$.districtId").isNull();
	}

	@Test
	void everyProblemIsReportedAtOnce() {
		assertThat(fieldsOf(create("{}"))).containsExactlyInAnyOrder("reminderType", "dueAt");
		assertThat(fieldsOf(create(json("OTHER", TOMORROW.minus(Duration.ofDays(2)), ""))))
			.containsExactlyInAnyOrder("title", "dueAt");
		assertThat(fieldsOf(create(forCrop(", \"plotId\": " + this.myPlot)))).containsExactly("plotId");
		assertThat(fieldsOf(create(json("WATERING", TOMORROW, "")))).containsExactly("plotId");
	}

	@ParameterizedTest
	@ValueSource(ints = { 0, -1, 61 })
	void theRepeatIsFrom1To60Days(int days) {
		assertThat(fieldsOf(create(forCrop(", \"repeatEveryDays\": " + days)))).containsExactly("repeatEveryDays");
	}

	@Test
	void aTooLongTitleIsRefused() {
		assertThat(fieldsOf(create(forCrop(", \"title\": \"" + "a".repeat(121) + "\"")))).containsExactly("title");
	}

	@Test
	void aCropOrPlotOfSomeoneElseIs404() {
		assertThat(create(json("WATERING", TOMORROW, ", \"cropCycleId\": " + this.theirCycle)))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(create(json("WATERING", TOMORROW, ", \"plotId\": " + this.theirPlot)))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(count("OPEN")).isZero();
	}

	@Test
	void aFinishedCropCannotGetANewReminder() {
		finishCrop();

		assertThat(create(forCrop(""))).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aReminderOfSomeoneElseIs404() {
		long id = add(forCrop(EVERY_3_DAYS));

		assertThat(send(HttpMethod.PUT, "/" + id, json("OTHER", TOMORROW, ", \"title\": \"Test\""), this.someoneElse,
				"FARMER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		for (String action : List.of("/done", "/skip", "/reopen")) {
			assertThat(send(HttpMethod.POST, "/" + id + action, null, this.someoneElse, "FARMER"))
				.hasStatus(HttpStatus.NOT_FOUND);
		}
		assertThat(send(HttpMethod.DELETE, "/" + id, null, this.someoneElse, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.GET, "", null, this.someoneElse, "FARMER")).hasStatusOk()
			.bodyJson()
			.extractingPath("$")
			.isEqualTo(List.of());
		assertThat(count("OPEN")).isOne();
	}

	@Test
	void openRemindersAreListedTheEarliestFirst() {
		long later = add(json("HARVEST", TOMORROW.plus(Duration.ofDays(5)), crop()));
		long sooner = add(forCrop(""));
		post(add(json("PLANTING", TOMORROW, crop())), "done");

		assertThat(ids("")).containsExactly(sooner, later);
	}

	@Test
	void doneRemindersAreListedTheLastOneFirst() {
		long first = add(forCrop(""));
		long second = add(forCrop(""));
		post(second, "done");
		post(first, "done");
		remove(add(forCrop("")));

		assertThat(ids("?status=DONE")).containsExactly(first, second);
		assertThat(send(HttpMethod.GET, "?status=DISMISSED", null, this.me, "FARMER"))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void everyFieldCanBeChanged() {
		long id = add(forCrop(EVERY_3_DAYS));
		Instant newTime = TOMORROW.plus(Duration.ofDays(2));

		MvcTestResult result = change(id,
				json("OTHER", newTime, ", \"title\": \"Weeding\", \"plotId\": " + this.myPlot));

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.reminderType").isEqualTo("OTHER");
		assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Weeding");
		assertThat(result).bodyJson().extractingPath("$.cropCycleId").isNull();
		assertThat(result).bodyJson().extractingPath("$.dueAt").isEqualTo(newTime.toString());
		assertThat(result).bodyJson().extractingPath("$.repeatEveryDays").isNull();
	}

	@Test
	void aLateReminderKeepsItsTimeWhenOnlyTheTitleChanges() {
		long id = add(forCrop(""));
		Instant late = makeLate(id, 2);

		assertThat(change(id, json("WATERING", late, crop() + ", \"title\": \"Test\""))).hasStatusOk();
		assertThat(fieldsOf(change(id, json("WATERING", late.plusSeconds(60), crop())))).containsExactly("dueAt");
	}

	@Test
	void aReminderThatIsNotOpenCannotBeChanged() {
		long done = add(forCrop(""));
		post(done, "done");
		long removed = add(forCrop(""));
		remove(removed);

		assertThat(change(done, forCrop(""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(change(removed, forCrop(""))).hasStatus(HttpStatus.CONFLICT);
		assertThat(post(removed, "done")).hasStatus(HttpStatus.CONFLICT);
		assertThat(post(removed, "reopen")).hasStatus(HttpStatus.CONFLICT);
		assertThat(remove(done)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aOneTimeReminderIsDoneOnceAndCanBeOpenedAgain() {
		long id = add(forCrop(""));

		MvcTestResult done = post(id, "done");
		assertThat(done).hasStatusOk();
		assertThat(done).bodyJson().extractingPath("$.reminder.status").isEqualTo("DONE");
		assertThat(done).bodyJson().extractingPath("$.next").isNull();
		assertThat(count("OPEN")).isZero();

		assertThat(post(id, "reopen")).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("OPEN");
	}

	@Test
	void afterMissedDaysThereIsOnlyOneNextReminderInTheFuture() {
		long id = add(forCrop(EVERY_3_DAYS + ", \"title\": \"Test drip line\""));
		Instant late = makeLate(id, 10);

		MvcTestResult done = post(id, "done");

		assertThat(done).hasStatusOk();
		assertThat(done).bodyJson().extractingPath("$.next.dueAt").isEqualTo(late.plus(Duration.ofDays(12)).toString());
		assertThat(done).bodyJson().extractingPath("$.next.title").isEqualTo("Test drip line");
		assertThat(done).bodyJson().extractingPath("$.next.repeatEveryDays").isEqualTo(3);
		assertThat(done).bodyJson().extractingPath("$.next.plotName").isEqualTo("North Field");
		assertThat(count("OPEN")).isOne();
	}

	@Test
	void tapsAtTheSameMomentAddOneNextReminder() {
		long id = add(forCrop(EVERY_3_DAYS));

		List<Integer> answers = Stream
			.generate(() -> CompletableFuture.supplyAsync(() -> post(id, "done").getResponse().getStatus()))
			.limit(4)
			.toList()
			.stream()
			.map(CompletableFuture::join)
			.toList();

		assertThat(answers).containsOnly(200);
		assertThat(count("DONE")).isOne();
		assertThat(count("OPEN")).isOne();
	}

	@Test
	void aSkippedTimeIsNotDoneButTheNextOneComes() {
		long id = add(forCrop(EVERY_3_DAYS));

		assertThat(post(id, "skip")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.next.dueAt")
			.isEqualTo(TOMORROW.plus(Duration.ofDays(3)).toString());
		assertThat(ids("?status=DONE")).isEmpty();
		assertThat(post(id, "skip")).hasStatus(HttpStatus.CONFLICT);
		assertThat(post(add(forCrop("")), "skip")).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aRepeatingReminderIsNotOpenedAgain() {
		long id = add(forCrop(EVERY_3_DAYS));
		post(id, "done");

		assertThat(post(id, "reopen")).hasStatus(HttpStatus.CONFLICT);
		assertThat(count("OPEN")).isOne();
	}

	@Test
	void aLastDayWithFiveDigitsInTheYearIsRefused() {
		assertThat(fieldsOf(create(forCrop(EVERY_3_DAYS + ", \"repeatUntil\": \"+12026-01-01\""))))
			.containsExactly("repeatUntil");
	}

	@Test
	void theRepeatsEndAfterTheLastDay() {
		long id = add(forCrop(EVERY_3_DAYS + ", \"repeatUntil\": \"" + day(3) + "\""));

		assertThat(post(id, "done")).hasStatusOk().bodyJson().extractingPath("$.next").isNull();
	}

	@Test
	void removingStopsTheRepeatsAndTwiceIsFine() {
		long id = add(forCrop(EVERY_3_DAYS));

		assertThat(remove(id)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(remove(id)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(ids("")).isEmpty();
		assertThat(count("DISMISSED")).isOne();
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	void aFinishedCropOrArchivedPlotKeepsTheReminderButEndsTheRepeats(boolean finished) {
		long id = add(forCrop(EVERY_3_DAYS));
		if (finished) {
			finishCrop();
		}
		else {
			this.jdbc.update("update plots set archived_at = now() where id = ?", this.myPlot);
		}

		MvcTestResult list = send(HttpMethod.GET, "", null, this.me, "FARMER");
		assertThat(list).bodyJson().extractingPath("$[0].placeInUse").isEqualTo(false);
		assertThat(list).bodyJson().extractingPath("$[0].districtId").isEqualTo(finished ? 4 : null);
		assertThat(list).bodyJson().extractingPath("$[0].crop.nameEn").isEqualTo("Test Beans");
		// It may still be changed without choosing another crop
		assertThat(change(id, forCrop(EVERY_3_DAYS + ", \"title\": \"Test\""))).hasStatusOk();
		assertThat(post(id, "done")).hasStatusOk().bodyJson().extractingPath("$.next").isNull();
	}

	private long cycle(long plotId, int cropId) {
		return this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, cropId);
	}

	private void finishCrop() {
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED' where id = ?",
				this.myCycle);
	}

	/** Moves the reminder this many days before tomorrow's time. */
	private Instant makeLate(long id, int days) {
		this.jdbc.update("update farm_reminders set due_at = due_at - make_interval(days => ?) where id = ?", days + 1,
				id);
		return TOMORROW.minus(Duration.ofDays(days + 1));
	}

	private int count(String status) {
		return this.jdbc.queryForObject("select count(*) from farm_reminders where status = ?", Integer.class, status);
	}

	/** The Sri Lanka day of this many days from now. */
	private static LocalDate day(int days) {
		return LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(days);
	}

	private String crop() {
		return ", \"cropCycleId\": " + this.myCycle;
	}

	private String forCrop(String more) {
		return json("WATERING", TOMORROW, crop() + more);
	}

	private static String json(String type, Instant dueAt, String more) {
		return "{\"reminderType\": \"%s\", \"dueAt\": \"%s\"%s}".formatted(type, dueAt, more);
	}

	private long add(String json) {
		assertThat(create(json)).hasStatus(HttpStatus.CREATED);
		return this.jdbc.queryForObject("select max(id) from farm_reminders", Long.class);
	}

	private List<Long> ids(String query) {
		return read(send(HttpMethod.GET, query, null, this.me, "FARMER"), "$[*].id").stream()
			.map((id) -> ((Number) id).longValue())
			.toList();
	}

	private MvcTestResult create(String json) {
		return send(HttpMethod.POST, "", json, this.me, "FARMER");
	}

	private MvcTestResult change(long id, String json) {
		return send(HttpMethod.PUT, "/" + id, json, this.me, "FARMER");
	}

	private MvcTestResult post(long id, String action) {
		return send(HttpMethod.POST, "/" + id + "/" + action, null, this.me, "FARMER");
	}

	private MvcTestResult remove(long id) {
		return send(HttpMethod.DELETE, "/" + id, null, this.me, "FARMER");
	}

	private MvcTestResult send(HttpMethod method, String path, String json, long userId, String role) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		var request = this.mvc.method(method)
			.uri(REMINDERS + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		return read(result, "$.errors[*].field").stream().map(String::valueOf).toList();
	}

	private static List<Object> read(MvcTestResult result, String path) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), path);
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
