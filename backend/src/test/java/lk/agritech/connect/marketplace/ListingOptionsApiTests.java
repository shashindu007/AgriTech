package lk.agritech.connect.marketplace;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
 * The asking price, smallest quantity and pickup or delivery of a listing (ATC-055): real
 * tokens, the whole security filter chain and a real database. Crops, farms, people and
 * prices are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ListingOptionsApiTests {

	private static final String LISTINGS = "/api/marketplace/listings";

	private static final int KG = 5;

	private static final int PIECE = 9;

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long cycle;

	private long harvest;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.jdbc.update("insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE')");
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Secret Farm"), "Secret Field");
		this.cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select ?, id, date '2026-12-01', date '2027-03-01' from crops returning id
				""", Long.class, plotId);
		this.harvest = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg)
				values (?, date '2026-12-10', 100, 5, 100) returning id
				""", Long.class, this.cycle);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void theOptionsAreSavedWithAHarvestListing() {
		MvcTestResult result = create(harvested("60", options("380.50", "10.5", "\"BOTH\"")));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.askingPricePerUnit").isEqualTo(380.5);
		assertThat(result).bodyJson().extractingPath("$.minOrderQuantity").isEqualTo(10.5);
		assertThat(result).bodyJson().extractingPath("$.deliveryOption").isEqualTo("BOTH");
	}

	@Test
	void theOptionsAreSavedWithPlannedProduce() {
		MvcTestResult result = create(planned("300", PIECE, options("25", "50", "\"PICKUP\"")));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.askingPricePerUnit").isEqualTo(25.0);
		assertThat(result).bodyJson().extractingPath("$.minOrderQuantity").isEqualTo(50.0);
		assertThat(result).bodyJson().extractingPath("$.deliveryOption").isEqualTo("PICKUP");
	}

	@ParameterizedTest
	@ValueSource(
			strings = { "", ", \"askingPricePerUnit\": null, \"minOrderQuantity\": null, \"deliveryOption\": null" })
	void everyOptionCanBeLeftOut(String options) {
		MvcTestResult result = create(harvested("60", options));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertNoOptions(result);
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "1.005", "10000000000" })
	void aWrongPriceIsRefused(String price) {
		assertThat(fieldsOf(create(harvested("60", options(price, "null", "null")))))
			.containsOnly("askingPricePerUnit");
		assertThat(fieldsOf(update(listing(), edit("60", options(price, "null", "null"), 0))))
			.containsOnly("askingPricePerUnit");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "1.0005", "1000000000", "60.001" })
	void aWrongMinimumIsRefusedAndNothingIsKept(String minimum) {
		assertThat(fieldsOf(create(harvested("60", options("null", minimum, "null")))))
			.containsOnly("minOrderQuantity");
		assertThat(fieldsOf(create(planned("60", KG, options("null", minimum, "null")))))
			.containsOnly("minOrderQuantity");
		assertThat(committed()).isEqualByComparingTo("0");
		assertThat(fieldsOf(update(listing(), edit("60", options("null", minimum, "null"), 0))))
			.containsOnly("minOrderQuantity");
	}

	@Test
	void theMinimumCanBeEverything() {
		assertThat(create(harvested("60", options("null", "60", "null")))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void theMinimumOfPiecesIsAWholeNumber() {
		String half = options("null", "10.5", "null");
		assertThat(fieldsOf(create(planned("60", PIECE, half)))).containsExactly("minOrderQuantity");

		this.jdbc.update("update harvests set unit_id = ?, quantity_kg = null", PIECE);
		assertThat(fieldsOf(create(harvested("60", half)))).containsExactly("minOrderQuantity");
		// The quantity was kept first, and is given back with the error
		assertThat(committed()).isEqualByComparingTo("0");
		assertThat(fieldsOf(update(listing(), edit("60", half, 0)))).containsExactly("minOrderQuantity");
	}

	@Test
	void anotherDeliveryOptionIsRefused() {
		assertThat(create(harvested("60", options("null", "null", "\"DRONE\"")))).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void theOptionsCanBeChangedAndRemoved() {
		long id = listing();

		MvcTestResult changed = update(id, edit("60", options("400", "5", "\"DELIVERY\""), 0));
		assertThat(changed).hasStatusOk().bodyJson().extractingPath("$.askingPricePerUnit").isEqualTo(400.0);
		assertThat(changed).bodyJson().extractingPath("$.minOrderQuantity").isEqualTo(5.0);
		assertThat(changed).bodyJson().extractingPath("$.deliveryOption").isEqualTo("DELIVERY");

		MvcTestResult removed = update(id, edit("60", "", 1));
		assertThat(removed).hasStatusOk();
		assertNoOptions(removed);
	}

	@Test
	void theQuantityCannotGoBelowTheMinimum() {
		long id = listing();

		assertThat(fieldsOf(update(id, edit("5", options("null", "10", "null"), 0))))
			.containsExactly("minOrderQuantity");
		assertThat(update(id, edit("10", options("null", "10", "null"), 0))).hasStatusOk();
	}

	@Test
	void aBuyerSeesTheOptionsButNotWhoseTheyAreOrTheFarm() throws UnsupportedEncodingException {
		publish(create(harvested("60", options("380.50", "10", "\"BOTH\""))));

		MvcTestResult result = search();
		Map<String, Object> item = JsonPath.read(result.getResponse().getContentAsString(), "$.items[0]");
		assertThat(item).containsEntry("askingPricePerUnit", 380.5)
			.containsEntry("minOrderQuantity", 10.0)
			.containsEntry("deliveryOption", "BOTH");
		assertThat(result).bodyText().doesNotContain("Secret", "farmer", "phone", "email");
	}

	@Test
	void aBuyerSeesAListingWithoutOptions() {
		publish(create(harvested("60", "")));

		MvcTestResult result = search();
		assertThat(result).bodyJson().extractingPath("$.items[0].askingPricePerUnit").isNull();
		assertThat(result).bodyJson().extractingPath("$.items[0].minOrderQuantity").isNull();
		assertThat(result).bodyJson().extractingPath("$.items[0].deliveryOption").isNull();
	}

	/** Without this, the last part of a listing could never be sold. */
	@ParameterizedTest
	@CsvSource({ "8, 201", "7, 400" })
	void whenLessThanTheMinimumIsLeftABuyerMayTakeAllOfIt(String quantity, int status) {
		long id = publish(create(harvested("60", options("null", "10", "null"))));
		this.jdbc.update("update produce_listings set quantity_available = 8");

		assertThat(search()).bodyJson().extractingPath("$.items[0].minOrderQuantity").isEqualTo(8.0);
		assertThat(send(HttpMethod.POST, LISTINGS + "/" + id + "/offers", """
				{"pricePerUnit": 100, "quantity": %s, "lastDay": "%s"}
				""".formatted(quantity, TODAY), this.buyer, "BUYER")).hasStatus(status);
	}

	private static void assertNoOptions(MvcTestResult result) {
		assertThat(result).bodyJson().extractingPath("$.askingPricePerUnit").isNull();
		assertThat(result).bodyJson().extractingPath("$.minOrderQuantity").isNull();
		assertThat(result).bodyJson().extractingPath("$.deliveryOption").isNull();
	}

	/** A saved draft of 60, with all options. */
	private long listing() {
		return idOf(create(harvested("60", options("300", "10", "\"PICKUP\""))));
	}

	private long publish(MvcTestResult created) {
		long id = idOf(created);
		assertThat(send(HttpMethod.POST, LISTINGS + "/" + id + "/status", "{\"status\": \"ACTIVE\", \"version\": 0}",
				this.farmer, "FARMER"))
			.hasStatusOk();
		return id;
	}

	private BigDecimal committed() {
		return this.jdbc.queryForObject("select quantity_committed from harvests", BigDecimal.class);
	}

	/** The values are JSON, so a text needs its own quotes. */
	private static String options(String price, String minimum, String delivery) {
		return ", \"askingPricePerUnit\": %s, \"minOrderQuantity\": %s, \"deliveryOption\": %s".formatted(price,
				minimum, delivery);
	}

	private String harvested(String quantity, String options) {
		return "{\"listingKind\": \"HARVESTED\", \"harvestId\": %d, \"quantity\": %s%s}".formatted(this.harvest,
				quantity, options);
	}

	private String planned(String quantity, int unitId, String options) {
		return """
				{"listingKind": "PLANNED", "cropCycleId": %d, "quantity": %s, "unitId": %d, "readyDate": "%s"%s}
				""".formatted(this.cycle, quantity, unitId, TODAY, options);
	}

	private static String edit(String quantity, String options, int version) {
		return "{\"quantity\": %s, \"version\": %d%s}".formatted(quantity, version, options);
	}

	private MvcTestResult create(String json) {
		return send(HttpMethod.POST, LISTINGS, json, this.farmer, "FARMER");
	}

	private MvcTestResult update(long id, String json) {
		return send(HttpMethod.PUT, LISTINGS + "/" + id, json, this.farmer, "FARMER");
	}

	private MvcTestResult search() {
		return send(HttpMethod.GET, LISTINGS, null, this.buyer, "BUYER");
	}

	private MvcTestResult send(HttpMethod method, String uri, String json, long userId, String role) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		var request = this.mvc.method(method).uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		if (json != null) {
			request = request.contentType(MediaType.APPLICATION_JSON).content(json);
		}
		return request.exchange();
	}

	private static long idOf(MvcTestResult created) {
		assertThat(created).hasStatus(HttpStatus.CREATED);
		return ((Number) read(created, "$.id")).longValue();
	}

	private static List<String> fieldsOf(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		return read(result, "$.errors[*].field");
	}

	private static <T> T read(MvcTestResult result, String path) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), path);
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
