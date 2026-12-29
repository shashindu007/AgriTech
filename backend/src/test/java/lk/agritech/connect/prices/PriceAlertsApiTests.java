package lk.agritech.connect.prices;

import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.prices.events.PricesSaved;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Price alerts (ATC-052) from the outside: real tokens, a real database, and prices that
 * an administrator adds. Crops, markets, prices and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class PriceAlertsApiTests {

	private static final String ALERTS = "/api/prices/alerts";

	private static final String ANY_MARKET = "null";

	private static final String ABOVE_350 = "{\"direction\": \"AT_OR_ABOVE\", \"targetPriceLkr\": 350}";

	private static final long ADMIN = 1;

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ApplicationEventPublisher events;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private PriceTestData data;

	private FarmsTestData farms;

	private LocalDate today;

	private long me;

	private long someoneElse;

	private int beans;

	private int marketA;

	@BeforeEach
	void createTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.today = LocalDate.now(ZoneId.of("Asia/Colombo"));
		this.me = this.farms.farmer();
		this.someoneElse = this.farms.farmer();
		this.beans = this.data.crop("Test Beans");
		this.marketA = this.data.market("Test Market A");
		this.data.market("Test Market B");
	}

	@AfterEach
	void deleteAll() {
		this.data.waitForAlertChecks();
		this.data.deleteAll();
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(ALERTS).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHavePriceAlerts(String role) {
		assertThat(send(HttpMethod.GET, ALERTS, null, this.me, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(send(HttpMethod.POST, ALERTS, alert(ANY_MARKET, "350"), this.me, role))
			.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void anAlertHasACropAMarketAUnitAndAPrice() {
		MvcTestResult result = create(alert(String.valueOf(this.marketA), "350.50"));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.market.name").isEqualTo("Test Market A");
		assertThat(result).bodyJson().extractingPath("$.priceType").isEqualTo("WHOLESALE");
		assertThat(result).bodyJson().extractingPath("$.unit.code").isEqualTo("KG");
		assertThat(result).bodyJson().extractingPath("$.direction").isEqualTo("AT_OR_ABOVE");
		assertThat(result).bodyJson().extractingPath("$.targetPriceLkr").isEqualTo(350.5);
		assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.reachedAt").isNull();
		assertThat(create(alert(ANY_MARKET, "350"))).hasStatus(HttpStatus.CREATED)
			.bodyJson()
			.extractingPath("$.market")
			.isNull();
	}

	@Test
	void everyWrongFieldIsReportedAtOnce() {
		assertThat(fieldsOf(create("{}"))).containsExactlyInAnyOrder("cropId", "priceType", "unitId", "direction",
				"targetPriceLkr");
		// Unit 1 is an acre
		assertThat(fieldsOf(create("""
				{"cropId": 999999, "marketId": 999999, "priceType": "WHOLESALE", "unitId": 1,
				 "direction": "AT_OR_ABOVE", "targetPriceLkr": 350}
				"""))).containsExactlyInAnyOrder("cropId", "marketId", "unitId");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "350.123", "12345678901" })
	void aPriceThatCannotBeAPriceIsRefused(String price) {
		assertThat(fieldsOf(create(alert(ANY_MARKET, price)))).containsExactly("targetPriceLkr");
	}

	@Test
	void aDeactivatedCropOrUnitIsNotForNewAlertsButASavedOneKeepsIt() {
		long id = add(alert(ANY_MARKET, "350"));
		this.data.deactivateCrop("Test Beans");
		this.data.deactivateUnit("KG");

		assertThat(fieldsOf(create(alert(String.valueOf(this.marketA), "350")))).containsExactlyInAnyOrder("cropId",
				"unitId");
		assertThat(send(HttpMethod.PUT, ALERTS + "/" + id, ABOVE_350, this.me, "FARMER")).hasStatusOk();
		assertThat(ids()).containsExactly(id);
	}

	@Test
	void anAlertOfSomeoneElseIs404() {
		long id = add(alert(ANY_MARKET, "350"));

		assertThat(send(HttpMethod.PUT, ALERTS + "/" + id, ABOVE_350, this.someoneElse, "FARMER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.POST, ALERTS + "/" + id + "/reactivate", null, this.someoneElse, "FARMER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.DELETE, ALERTS + "/" + id, null, this.someoneElse, "FARMER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.GET, ALERTS, null, this.someoneElse, "FARMER")).hasStatusOk()
			.bodyJson()
			.extractingPath("$")
			.isEqualTo(List.of());
		assertThat(ids()).containsExactly(id);
	}

	@Test
	void theSameAlertTwiceIs409() {
		add(alert(ANY_MARKET, "350"));

		// Only the price is different
		assertThat(create(alert(ANY_MARKET, "400"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(create(alert(ANY_MARKET, "300").replace("AT_OR_ABOVE", "AT_OR_BELOW")))
			.hasStatus(HttpStatus.CREATED);
		assertThat(create(alert(String.valueOf(this.marketA), "350"))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void atMost20AlertsAreActive() {
		long reached = add(alert(ANY_MARKET, "350"));
		this.jdbc.update("update price_alerts set is_active = false, last_triggered_at = now()");
		for (int i = 1; i <= 20; i++) {
			int crop = this.data.crop("Test Crop " + i);
			add(alert(ANY_MARKET, "350").replace("\"cropId\": " + this.beans, "\"cropId\": " + crop));
		}

		assertThat(create(alert(String.valueOf(this.marketA), "350"))).hasStatus(HttpStatus.CONFLICT);
		assertThat(reactivate(reached)).hasStatus(HttpStatus.CONFLICT);
		assertThat(send(HttpMethod.PUT, ALERTS + "/" + reached, ABOVE_350, this.me, "FARMER"))
			.hasStatus(HttpStatus.CONFLICT);
		// The reached one is the last
		assertThat(ids()).hasSize(21).endsWith(reached);
	}

	@Test
	void aPriceThatReachesTheTargetIsToldOnceAndSwitchesTheAlertOff() {
		long id = add(alert(ANY_MARKET, "350"));

		addPrice("Test Market A", this.today, "WHOLESALE", "KG", "380");
		addPrice("Test Market B", this.today, "WHOLESALE", "KG", "390");

		assertThat(messages()).singleElement()
			.satisfies((message) -> assertThat(message).containsEntry("user_id", this.me)
				.containsEntry("link", "/prices/alerts?alert=" + id)
				.containsEntry("price", "380.00")
				.containsEntry("market", "Test Market A"));
		MvcTestResult list = send(HttpMethod.GET, ALERTS, null, this.me, "FARMER");
		assertThat(list).bodyJson().extractingPath("$[0].active").isEqualTo(false);
		assertThat(list).bodyJson().extractingPath("$[0].reachedAt").isNotNull();
	}

	@Test
	void aFileWithTwoMarketsIsOneMessageWithTheBestPrice() {
		add(alert(ANY_MARKET, "350"));
		String file = "crop,variety,market,price_type,unit,price_min,price_max,price_avg\n"
				+ "Test Beans,,Test Market A,WHOLESALE,KG,,,360\n" + "Test Beans,,Test Market B,WHOLESALE,KG,,,380\n";

		assertThat(this.mvc.post()
			.uri("/api/admin/prices/imports")
			.multipart()
			.file(new MockMultipartFile("file", "prices.csv", "text/csv", file.getBytes(StandardCharsets.UTF_8)))
			.param("sourceCode", "HARTI")
			.param("reportDate", this.today.toString())
			.header(HttpHeaders.AUTHORIZATION, token(ADMIN, "ADMIN"))
			.exchange()).hasStatus(HttpStatus.CREATED);
		this.data.waitForAlertChecks();

		assertThat(messages()).singleElement()
			.satisfies((message) -> assertThat(message).containsEntry("price", "380.00")
				.containsEntry("market", "Test Market B"));
	}

	/** The alert waits for Rs 350 or more, wholesale, per kilogram, at Test Market A. */
	@ParameterizedTest
	@CsvSource({ "Test Market A, 0, WHOLESALE, KG, 349.99", "Test Market B, 0, WHOLESALE, KG, 380",
			"Test Market A, 0, RETAIL, KG, 380", "Test Market A, 0, WHOLESALE, G, 380",
			"Test Market A, 8, WHOLESALE, KG, 380" })
	void anyOtherPriceIsNotTold(String market, int daysOld, String priceType, String unit, String price) {
		add(alert(String.valueOf(this.marketA), "350"));

		addPrice(market, this.today.minusDays(daysOld), priceType, unit, price);

		assertThat(messages()).isEmpty();
		assertThat(send(HttpMethod.GET, ALERTS, null, this.me, "FARMER")).bodyJson()
			.extractingPath("$[0].active")
			.isEqualTo(true);
	}

	@Test
	void aReportOf7DaysAgoStillCounts() {
		add(alert(ANY_MARKET, "350"));

		addPrice("Test Market A", this.today.minusDays(7), "WHOLESALE", "KG", "380");

		assertThat(messages()).hasSize(1);
	}

	@Test
	void aCorrectedPriceCanReachTheTarget() {
		add(alert(ANY_MARKET, "350"));
		addPrice("Test Market A", this.today, "WHOLESALE", "KG", "38");
		assertThat(messages()).isEmpty();
		long price = this.jdbc.queryForObject("select id from market_prices", Long.class);

		assertThat(send(HttpMethod.PATCH, "/api/admin/prices/market-prices/" + price,
				"{\"unit\": \"KG\", \"priceAvg\": 380, \"reason\": \"Typed 38 instead of 380.\"}", ADMIN, "ADMIN"))
			.hasStatusOk();
		this.data.waitForAlertChecks();

		assertThat(messages()).singleElement()
			.satisfies((message) -> assertThat(message).containsEntry("price", "380.00"));
	}

	@Test
	void switchedOnAgainItWaitsForTheNextReport() {
		long id = add(alert(ANY_MARKET, "350"));
		addPrice("Test Market A", this.today, "WHOLESALE", "KG", "380");

		assertThat(reactivate(id)).hasStatusOk().bodyJson().extractingPath("$.active").isEqualTo(true);
		assertThat(reactivate(id)).hasStatusOk();
		// As after a restart in the middle of a check
		long importId = this.jdbc.queryForObject("select max(id) from price_imports", Long.class);
		new TransactionTemplate(this.transactionManager)
			.executeWithoutResult((status) -> this.events.publishEvent(new PricesSaved(importId)));
		this.data.waitForAlertChecks();
		assertThat(messages()).hasSize(1);

		addPrice("Test Market B", this.today, "WHOLESALE", "KG", "390");

		assertThat(messages()).hasSize(2);
	}

	@Test
	void aNewTargetSwitchesAReachedAlertOn() {
		long id = add(alert(ANY_MARKET, "350"));
		addPrice("Test Market A", this.today, "WHOLESALE", "KG", "380");

		MvcTestResult changed = send(HttpMethod.PUT, ALERTS + "/" + id,
				"{\"direction\": \"AT_OR_BELOW\", \"targetPriceLkr\": 300}", this.me, "FARMER");

		assertThat(changed).hasStatusOk();
		assertThat(changed).bodyJson().extractingPath("$.active").isEqualTo(true);
		assertThat(changed).bodyJson().extractingPath("$.direction").isEqualTo("AT_OR_BELOW");
		assertThat(changed).bodyJson().extractingPath("$.targetPriceLkr").isEqualTo(300.0);
		assertThat(changed).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
	}

	@Test
	void aReachedAlertCannotComeBackBesideANewerOne() {
		long reached = add(alert(ANY_MARKET, "350"));
		addPrice("Test Market A", this.today, "WHOLESALE", "KG", "380");
		add(alert(ANY_MARKET, "400"));

		assertThat(reactivate(reached)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aRemovedAlertIsGone() {
		long id = add(alert(ANY_MARKET, "350"));

		assertThat(send(HttpMethod.DELETE, ALERTS + "/" + id, null, this.me, "FARMER"))
			.hasStatus(HttpStatus.NO_CONTENT);
		assertThat(send(HttpMethod.DELETE, ALERTS + "/" + id, null, this.me, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
		addPrice("Test Market A", this.today, "WHOLESALE", "KG", "380");
		assertThat(messages()).isEmpty();
	}

	/** Test Beans, wholesale, this price or more for a kilogram. */
	private String alert(String marketId, String price) {
		return """
				{"cropId": %d, "marketId": %s, "priceType": "WHOLESALE", "unitId": %d, "direction": "AT_OR_ABOVE",
				 "targetPriceLkr": %s}
				""".formatted(this.beans, marketId, PriceTestData.KG, price);
	}

	private MvcTestResult create(String json) {
		return send(HttpMethod.POST, ALERTS, json, this.me, "FARMER");
	}

	private long add(String json) {
		MvcTestResult result = create(json);
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return JsonPath.<Integer>read(bodyOf(result), "$.id");
	}

	private MvcTestResult reactivate(long id) {
		return send(HttpMethod.POST, ALERTS + "/" + id + "/reactivate", null, this.me, "FARMER");
	}

	/** An administrator adds one price, and the alerts are checked. */
	private void addPrice(String market, LocalDate reportDate, String priceType, String unit, String average) {
		assertThat(send(HttpMethod.POST, "/api/admin/prices/market-prices", """
				{"sourceCode": "HARTI", "reportDate": "%s", "crop": "Test Beans", "market": "%s", "priceType": "%s",
				 "unit": "%s", "priceAvg": %s}
				""".formatted(reportDate, market, priceType, unit, average), ADMIN, "ADMIN"))
			.hasStatus(HttpStatus.CREATED);
		this.data.waitForAlertChecks();
	}

	private List<Map<String, Object>> messages() {
		return this.jdbc.queryForList("""
				select user_id, link, params ->> 'price' as price, params ->> 'market' as market
				from notifications where type = 'PRICE_ALERT' order by id
				""");
	}

	private List<Long> ids() {
		List<Integer> ids = JsonPath.read(bodyOf(send(HttpMethod.GET, ALERTS, null, this.me, "FARMER")), "$[*].id");
		return ids.stream().map(Integer::longValue).toList();
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		return JsonPath.read(bodyOf(result), "$.errors[*].field");
	}

	private MvcTestResult send(HttpMethod method, String path, String json, long userId, String role) {
		var request = this.mvc.method(method).uri(path).header(HttpHeaders.AUTHORIZATION, token(userId, role));
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private String token(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

	private static String bodyOf(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
