package lk.agritech.connect.prices;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The reference price list API (ATC-047) from the outside: real tokens, the whole
 * security filter chain and a real database.
 */
@IntegrationTest
@AutoConfigureMockMvc
class MarketPriceApiTests {

	private static final String PATH = "/api/prices/market-prices";

	private static final LocalDate MONDAY = LocalDate.of(2026, 11, 9);

	private static final LocalDate TUESDAY = LocalDate.of(2026, 11, 10);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private PriceTestData data;

	@BeforeEach
	void createTestData() {
		this.data = new PriceTestData(this.jdbc);
		this.data.deleteAll();
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		MvcTestResult result = this.mvc.get().uri(PATH).exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void roleWithoutAccessIs403() {
		MvcTestResult result = get(PATH, "OFFICER");

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "ADMIN" })
	void farmersBuyersAndAdminsCanSeeTheList(String role) {
		assertThat(get(PATH, role)).hasStatusOk();
	}

	@Test
	void emptyListWhenThereAreNoPricesYet() {
		MvcTestResult result = get(PATH, "FARMER");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.items").asArray().isEmpty();
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(0);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(0);
	}

	@Test
	void eachPriceShowsCropMarketTypeUnitDateAndSource() {
		int beans = this.data.crop("Beans");
		int green = this.data.variety(beans, "Green");
		int dambulla = this.data.market("Dambulla DEC");
		long report = this.data.priceImport(TUESDAY);
		this.data.price(beans, green, dambulla, report, "WHOLESALE", TUESDAY, "360.50", "400.50", "380.50");

		MvcTestResult result = get(PATH, "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[0].crop.nameEn").isEqualTo("Beans");
		assertThat(result).bodyJson().extractingPath("$.items[0].varietyName").isEqualTo("Green");
		assertThat(result).bodyJson().extractingPath("$.items[0].market.name").isEqualTo("Dambulla DEC");
		assertThat(result).bodyJson().extractingPath("$.items[0].market.districtId").isEqualTo(5);
		assertThat(result).bodyJson().extractingPath("$.items[0].priceType").isEqualTo("WHOLESALE");
		assertThat(result).bodyJson().extractingPath("$.items[0].unit.code").isEqualTo("KG");
		assertThat(result).bodyJson().extractingPath("$.items[0].unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.items[0].priceMinLkr").isEqualTo(360.5);
		assertThat(result).bodyJson().extractingPath("$.items[0].priceMaxLkr").isEqualTo(400.5);
		assertThat(result).bodyJson().extractingPath("$.items[0].priceAvgLkr").isEqualTo(380.5);
		assertThat(result).bodyJson().extractingPath("$.items[0].reportDate").isEqualTo("2026-11-10");
		assertThat(result).bodyJson().extractingPath("$.items[0].source.code").isEqualTo("HARTI");
		assertThat(result).bodyJson().extractingPath("$.items[0].source.updateFrequency").isEqualTo("DAILY");
		assertThat(result).bodyJson().extractingPath("$.items[0].updatedAt").isNotNull();
	}

	@Test
	void newestReportComesFirstThenCropName() {
		int beans = this.data.crop("Beans");
		int carrot = this.data.crop("Carrot");
		int dambulla = this.data.market("Dambulla DEC");
		long monday = this.data.priceImport(MONDAY);
		long tuesday = this.data.priceImport(TUESDAY);
		this.data.price(beans, null, dambulla, monday, "WHOLESALE", MONDAY, null, null, "350.00");
		this.data.price(carrot, null, dambulla, tuesday, "WHOLESALE", TUESDAY, null, null, "200.00");
		this.data.price(beans, null, dambulla, tuesday, "WHOLESALE", TUESDAY, null, null, "380.00");

		MvcTestResult result = get(PATH, "BUYER");

		assertThat(result).bodyJson()
			.extractingPath("$.items[*].crop.nameEn")
			.asArray()
			.containsExactly("Beans", "Carrot", "Beans");
		assertThat(result).bodyJson()
			.extractingPath("$.items[*].reportDate")
			.asArray()
			.containsExactly("2026-11-10", "2026-11-10", "2026-11-09");
	}

	@Test
	void returnsTheRequestedPage() {
		int dambulla = this.data.market("Dambulla DEC");
		long report = this.data.priceImport(TUESDAY);
		for (String name : new String[] { "Beans", "Cabbage", "Carrot" }) {
			this.data.price(this.data.crop(name), null, dambulla, report, "RETAIL", TUESDAY, null, null, "100.00");
		}

		MvcTestResult result = get(PATH + "?page=1&size=2", "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[*].crop.nameEn").asArray().containsExactly("Carrot");
		assertThat(result).bodyJson().extractingPath("$.page").isEqualTo(1);
		assertThat(result).bodyJson().extractingPath("$.size").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
	}

	@ParameterizedTest
	@ValueSource(strings = { "?size=0", "?size=101", "?page=-1" })
	void badPageOrSizeIs400(String query) {
		MvcTestResult result = get(PATH + query, "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
	}

	@Test
	void filtersByCrop() {
		Prices prices = addFilterTestPrices();

		MvcTestResult result = get(PATH + "?cropId=" + prices.carrot(), "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[*].crop.nameEn").asArray().containsOnly("Carrot");
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
	}

	@Test
	void filtersByMarket() {
		Prices prices = addFilterTestPrices();

		MvcTestResult result = get(PATH + "?marketId=" + prices.meegoda(), "FARMER");

		assertThat(result).bodyJson().extractingPath("$.items[*].market.name").asArray().containsOnly("Meegoda DEC");
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
	}

	@Test
	void filtersByPriceTypeSoWholesaleAndRetailAreNotMixed() {
		addFilterTestPrices();

		MvcTestResult result = get(PATH + "?priceType=RETAIL", "FARMER");

		assertThat(result).bodyJson().extractingPath("$.items[*].priceType").asArray().containsOnly("RETAIL");
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
	}

	@Test
	void dateRangeIncludesBothEndDays() {
		addFilterTestPrices();

		MvcTestResult result = get(PATH + "?from=2026-11-09&to=2026-11-10", "FARMER");

		assertThat(result).bodyJson()
			.extractingPath("$.items[*].reportDate")
			.asArray()
			.containsOnly("2026-11-09", "2026-11-10");
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(4);
	}

	@Test
	void allFiltersTogetherAndThePageCountFitsTheFilter() {
		Prices prices = addFilterTestPrices();

		MvcTestResult result = get(PATH + "?cropId=" + prices.beans() + "&marketId=" + prices.dambulla()
				+ "&priceType=WHOLESALE&from=2026-11-09&size=1", "BUYER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.items[*].reportDate").asArray().containsExactly("2026-11-10");
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
	}

	@Test
	void unknownCropGivesAnEmptyList() {
		addFilterTestPrices();

		MvcTestResult result = get(PATH + "?cropId=999999", "FARMER");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.items").asArray().isEmpty();
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(0);
	}

	@Test
	void dateRangeThatEndsBeforeItStartsIs400() {
		MvcTestResult result = get(PATH + "?from=2026-11-25&to=2026-11-01", "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
		assertThat(result).bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("The 'from' date must be on or before the 'to' date.");
	}

	@ParameterizedTest
	@ValueSource(strings = { "?from=25-11-2026", "?to=2026-13-01", "?priceType=CHEAP", "?cropId=beans" })
	void filterInWrongFormatIs400(String query) {
		MvcTestResult result = get(PATH + query, "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("BAD_REQUEST");
	}

	@ParameterizedTest
	@ValueSource(strings = { "?cropId=0", "?marketId=-1" })
	void idBelowOneIs400(String query) {
		MvcTestResult result = get(PATH + query, "FARMER");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_FAILED");
	}

	@Test
	void filterOptionsListOnlyCropsAndMarketsWithPricesByName() {
		addFilterTestPrices();
		this.data.crop("Aubergine");
		this.data.market("Colombo Manning Market");

		MvcTestResult result = get(PATH + "/filter-options", "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.crops[*].nameEn").asArray().containsExactly("Beans", "Carrot");
		assertThat(result).bodyJson()
			.extractingPath("$.markets[*].name")
			.asArray()
			.containsExactly("Dambulla DEC", "Meegoda DEC");
		assertThat(result).bodyJson().extractingPath("$.markets[0].districtId").isEqualTo(5);
	}

	@Test
	void filterOptionsNeedSignIn() {
		MvcTestResult result = this.mvc.get().uri(PATH + "/filter-options").exchange();

		assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void filterOptionsAreForbiddenForRolesWithoutAccess() {
		assertThat(get(PATH + "/filter-options", "OFFICER")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void saysWhenTheNewestPriceOfTheListWasSaved() {
		int beans = this.data.crop("Beans");
		int carrot = this.data.crop("Carrot");
		int dambulla = this.data.market("Dambulla DEC");
		long report = this.data.priceImport(TUESDAY);
		long beansPrice = this.data.price(beans, null, dambulla, report, "WHOLESALE", TUESDAY, null, null, "380.00");
		long carrotPrice = this.data.price(carrot, null, dambulla, report, "WHOLESALE", TUESDAY, null, null, "200.00");
		this.data.savedAt(beansPrice, Instant.parse("2026-11-10T04:30:00Z"));
		this.data.savedAt(carrotPrice, Instant.parse("2026-11-11T09:15:00Z"));

		// The newest of the whole list, even when it is not on this page (Beans comes
		// first)
		MvcTestResult firstPage = get(PATH + "?size=1", "FARMER");
		assertThat(firstPage).bodyJson().extractingPath("$.items[*].crop.nameEn").asArray().containsExactly("Beans");
		assertThat(firstPage).bodyJson().extractingPath("$.lastUpdatedAt").isEqualTo("2026-11-11T09:15:00Z");

		// Only the filtered prices count
		MvcTestResult onlyBeans = get(PATH + "?cropId=" + beans, "FARMER");
		assertThat(onlyBeans).bodyJson().extractingPath("$.lastUpdatedAt").isEqualTo("2026-11-10T04:30:00Z");
	}

	@Test
	void lastUpdatedIsEmptyWhenThereAreNoPrices() {
		MvcTestResult result = get(PATH, "FARMER");

		assertThat(result).hasStatusOk().bodyJson().extractingPath("$.lastUpdatedAt").isNull();
	}

	/**
	 * Five made-up prices:
	 * <ul>
	 * <li>Beans, Dambulla, wholesale: 8, 9 and 10 Nov</li>
	 * <li>Beans, Dambulla, retail: 10 Nov</li>
	 * <li>Carrot, Meegoda, wholesale: 9 Nov</li>
	 * </ul>
	 */
	private Prices addFilterTestPrices() {
		int beans = this.data.crop("Beans");
		int carrot = this.data.crop("Carrot");
		int dambulla = this.data.market("Dambulla DEC");
		int meegoda = this.data.market("Meegoda DEC");
		LocalDate sunday = MONDAY.minusDays(1);
		long sundayReport = this.data.priceImport(sunday);
		long mondayReport = this.data.priceImport(MONDAY);
		long tuesdayReport = this.data.priceImport(TUESDAY);
		this.data.price(beans, null, dambulla, sundayReport, "WHOLESALE", sunday, null, null, "340.00");
		this.data.price(beans, null, dambulla, mondayReport, "WHOLESALE", MONDAY, null, null, "350.00");
		this.data.price(beans, null, dambulla, tuesdayReport, "WHOLESALE", TUESDAY, null, null, "380.00");
		this.data.price(beans, null, dambulla, tuesdayReport, "RETAIL", TUESDAY, null, null, "450.00");
		this.data.price(carrot, null, meegoda, mondayReport, "WHOLESALE", MONDAY, null, null, "200.00");
		return new Prices(beans, carrot, dambulla, meegoda);
	}

	private record Prices(int beans, int carrot, int dambulla, int meegoda) {

	}

	private MvcTestResult get(String uri, String role) {
		String token = this.issuer.issue(1, Set.of(role)).value();
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

}
