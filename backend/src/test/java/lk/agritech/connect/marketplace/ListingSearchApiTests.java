package lk.agritech.connect.marketplace;

import java.io.UnsupportedEncodingException;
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
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The produce search (ATC-057): real tokens, the whole security filter chain and a real
 * database, because the matching is done in SQL. Listings and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ListingSearchApiTests {

	private static final String LISTINGS = "/api/marketplace/listings";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long plot;

	private int beans;

	private int tomato;

	@BeforeEach
	void createCrops() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.plot = this.farms.plot(this.farms.farm(this.farmer, "Secret Farm"), "Secret Field");
		// The Sinhala name has the invisible joiner, as in "ශ්‍රී"
		this.beans = crop("Beans", "බෝංචි ශ්\u200Dරී", "பீன்ஸ்");
		this.tomato = crop("Tomato", "තක්කාලි", null);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crop_varieties");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(LISTINGS).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@CsvSource({ "BUYER, 200", "FARMER, 200", "ADMIN, 200", "DEALER, 403", "OFFICER, 403" })
	void buyersFarmersAndAdministratorsSearch(String role, int status) {
		assertThat(search("", role)).hasStatus(status);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "PAUSED", "SOLD_OUT", "CLOSED", "REMOVED" })
	void onlyActiveListingsAreFound(String status) {
		long active = listing(this.beans, null);
		long other = listing(this.beans, null);
		this.jdbc.update("update produce_listings set status = ? where id = ?", status, other);

		assertThat(found("beans")).containsExactly(active);
		assertThat(found("")).containsExactly(active);
	}

	@Test
	void aListingWithNothingLeftIsNotFound() {
		listing(this.beans, null);
		this.jdbc.update("update produce_listings set quantity_available = 0");

		assertThat(found("beans")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "beans", "BEANS", " ean ", "බෝංචි", "බෝං", "ශ්රී", "ශ්\u200Dරී", "பீன்ஸ்", "green", "පච්ච",
			"green beans", "beans green", "beans,", "beans, green", "බෝංචි green" })
	void findsACropOrVarietyInEveryLanguage(String text) {
		long greenBeans = listing(this.beans, variety(this.beans, "Test Green", "පච්ච"));
		listing(this.tomato, null);

		assertThat(found(text)).containsExactly(greenBeans);
	}

	@ParameterizedTest
	@ValueSource(strings = { "tomatoe", "tomatos", "tomatto", "tomata" })
	void aSmallTypingMistakeIsNoProblem(String text) {
		long tomatoes = listing(this.tomato, null);
		listing(this.beans, null);

		assertThat(found(text)).containsExactly(tomatoes);
	}

	@ParameterizedTest
	@ValueSource(strings = { "carrot", "beans tomato", "%", "_", "\\", "'", "තක්කාරි", "xyz" })
	void otherTextFindsNothing(String text) {
		listing(this.beans, null);
		listing(this.tomato, null);

		MvcTestResult result = search(text, "BUYER");
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items").asArray().isEmpty();
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(0);
	}

	@Test
	void exactMatchesComeFirstThenTheNewest() {
		int tomatillo = crop("Tomatto", null, null);
		long oldTomato = listing(this.tomato, null);
		long newTomato = listing(this.tomato, null);
		long similar = listing(tomatillo, null);

		assertThat(found("tomato")).containsExactly(newTomato, oldTomato, similar);
		assertThat(found("")).containsExactly(similar, newTomato, oldTomato);
	}

	@Test
	void theResultHasPages() {
		long first = listing(this.beans, null);
		listing(this.beans, null);
		listing(this.beans, null);

		MvcTestResult last = send("beans", "1", "2", "BUYER");

		assertThat(last).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly((int) first);
		assertThat(last).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
		assertThat(last).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
		assertThat(send("beans", "2147483647", "100", "BUYER")).hasStatusOk();
	}

	@Test
	void aBuyerSeesTheProduceButNotWhoseItIs() throws UnsupportedEncodingException {
		listing(this.beans, variety(this.beans, "Test Green", null));
		this.jdbc.update("update produce_listings set quantity_available = 45");

		MvcTestResult result = search("beans", "BUYER");
		Map<String, Object> item = JsonPath.read(result.getResponse().getContentAsString(), "$.items[0]");

		// A new field here must be safe for every buyer to see
		assertThat(item).containsOnlyKeys("id", "listingKind", "crop", "variety", "gradeCode", "quantityAvailable",
				"minOrderQuantity", "unit", "unitKind", "readyDate", "district", "askingPricePerUnit", "deliveryOption",
				"photoUrls", "sellerVerified");
		assertThat(item).containsEntry("listingKind", "PLANNED")
			.containsEntry("quantityAvailable", 45.0)
			.containsEntry("readyDate", "2099-03-01");
		assertThat(result).bodyJson().extractingPath("$.items[0].variety.nameEn").isEqualTo("Test Green");
		assertThat(result).bodyJson().extractingPath("$.items[0].unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.items[0].district.nameEn").isEqualTo("Kandy");
		assertThat(result).bodyText().doesNotContain("Secret");
	}

	@Test
	void wrongValuesAreRefused() {
		assertThat(search("a".repeat(101), "BUYER")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(search("a".repeat(100), "BUYER")).hasStatusOk();
		assertThat(send("", "-1", "20", "BUYER")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(send("", "0", "101", "BUYER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private List<Long> found(String text) {
		MvcTestResult result = search(text, "BUYER");
		assertThat(result).hasStatusOk();
		try {
			List<Integer> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
			return ids.stream().map(Integer::longValue).toList();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private MvcTestResult search(String text, String role) {
		return send(text, "0", "20", role);
	}

	private MvcTestResult send(String text, String page, String size, String role) {
		String token = this.issuer.issue(this.farmer, Set.of(role)).value();
		return this.mvc.get()
			.uri(LISTINGS)
			.param("q", text)
			.param("page", page)
			.param("size", size)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

	private int crop(String english, String sinhala, String tamil) {
		return this.jdbc.queryForObject(
				"insert into crops (name_en, name_si, name_ta, category) values (?, ?, ?, 'VEGETABLE') returning id",
				Integer.class, english, sinhala, tamil);
	}

	private int variety(int cropId, String english, String sinhala) {
		return this.jdbc.queryForObject(
				"insert into crop_varieties (crop_id, name, name_si) values (?, ?, ?) returning id", Integer.class,
				cropId, english, sinhala);
	}

	/** 60 kg in Kandy, active. */
	private long listing(int cropId, Integer varietyId) {
		long cycleId = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, this.plot, cropId);
		return this.jdbc.queryForObject(
				"""
						insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, variety_id, quantity_total,
						                              quantity_available, unit_id, ready_date, district_id, status)
						values (?, 'PLANNED', ?, ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
						""",
				Long.class, this.farmer, cycleId, cropId, varietyId);
	}

}
