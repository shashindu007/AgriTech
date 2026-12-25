package lk.agritech.connect.farms;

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
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A farmer's farms (ATC-010) from the outside: real tokens, the whole security filter
 * chain and a real database.
 */
@IntegrationTest
@AutoConfigureMockMvc
class FarmsApiTests {

	private static final String FARMS = "/api/farms/farms";

	private static final String GOOD = """
			{"name": " Hill Farm ", "districtId": 4, "village": "  "}
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData data;

	private long me;

	private long someoneElse;

	@BeforeEach
	void createUsers() {
		this.data = new FarmsTestData(this.jdbc);
		this.data.deleteAll();
		this.me = this.data.farmer();
		this.someoneElse = this.data.farmer();
	}

	@AfterEach
	void removeTestData() {
		this.data.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(FARMS).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersHaveFarms(String role) {
		MvcTestResult result = this.mvc.get()
			.uri(FARMS)
			.header(HttpHeaders.AUTHORIZATION, bearer(this.me, role))
			.exchange();

		assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
	}

	@Test
	void addsAFarmAndListsIt() {
		MvcTestResult created = send("POST", FARMS, GOOD, this.me);

		assertThat(created).hasStatus(HttpStatus.CREATED);
		assertThat(created).bodyJson().extractingPath("$.name").isEqualTo("Hill Farm");
		assertThat(created).bodyJson().extractingPath("$.districtId").isEqualTo(4);
		assertThat(created).bodyJson().extractingPath("$.village").isNull();
		assertThat(created).bodyJson().extractingPath("$.plotCount").isEqualTo(0);

		MvcTestResult list = get(FARMS, this.me);
		assertThat(list).bodyJson().extractingPath("$.length()").isEqualTo(1);
		assertThat(list).bodyJson().extractingPath("$[0].name").isEqualTo("Hill Farm");
	}

	@Test
	void theListShowsOnlyMyFarmsWithTheirPlotCount() {
		long mine = this.data.farm(this.me, "B Farm");
		this.data.plot(mine, "North");
		this.data.farm(this.me, "A Farm");
		this.data.farm(this.someoneElse, "Other Farm");

		MvcTestResult list = get(FARMS, this.me);

		assertThat(list).bodyJson().extractingPath("$[*].name").asArray().containsExactly("A Farm", "B Farm");
		assertThat(list).bodyJson().extractingPath("$[1].plotCount").isEqualTo(1);
	}

	@Test
	void someoneElsesFarmIsNotFoundNotForbidden() {
		long theirs = this.data.farm(this.someoneElse, "Other Farm");

		MvcTestResult read = get(FARMS + "/" + theirs, this.me);
		MvcTestResult change = send("PUT", FARMS + "/" + theirs, GOOD, this.me);

		assertThat(read).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(read).bodyJson().extractingPath("$.code").isEqualTo("NOT_FOUND");
		assertThat(change).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(this.jdbc.queryForObject("select name from farms where id = ?", String.class, theirs))
			.isEqualTo("Other Farm");
	}

	@Test
	void changesMyFarm() {
		long mine = this.data.farm(this.me, "Old Name");

		MvcTestResult result = send("PUT", FARMS + "/" + mine, """
				{"name": "New Name", "districtId": 7, "village": "Test Village"}
				""", this.me);

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("New Name");
		assertThat(result).bodyJson().extractingPath("$.districtId").isEqualTo(7);
		assertThat(result).bodyJson().extractingPath("$.village").isEqualTo("Test Village");
	}

	@Test
	void twoOfMyFarmsCannotShareAName() {
		this.data.farm(this.me, "hill farm");

		MvcTestResult result = send("POST", FARMS, GOOD, this.me);

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
	}

	@Test
	void renamingToAnotherOfMyFarmsNamesIs409() {
		this.data.farm(this.me, "Hill Farm");
		long other = this.data.farm(this.me, "River Farm");

		assertThat(send("PUT", FARMS + "/" + other, GOOD, this.me)).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void anotherFarmerMayUseTheSameName() {
		this.data.farm(this.someoneElse, "Hill Farm");

		assertThat(send("POST", FARMS, GOOD, this.me)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void listsEachBadField() {
		MvcTestResult result = send("POST", FARMS, """
				{"name": " ", "village": "%s"}
				""".formatted("x".repeat(101)), this.me);

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.contains("name", "districtId", "village");
	}

	@Test
	void aNullCharacterInTheTextsIs400NotAServerError() {
		MvcTestResult result = send("POST", FARMS, """
				{"name": "Hill\\u0000Farm", "districtId": 4, "village": "Test\\u0000Village"}
				""", this.me);

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().contains("name", "village");
	}

	@Test
	void anUnknownDistrictIsAFieldError() {
		MvcTestResult result = send("POST", FARMS, GOOD.replace("4", "99"), this.me);

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("districtId");
	}

	@Test
	void formOptionsListDistrictsAndOnlyAreaUnits() {
		MvcTestResult result = get("/api/farms/form-options", this.me);

		assertThat(result).hasStatus(HttpStatus.OK);
		assertThat(result).bodyJson().extractingPath("$.districts.length()").isEqualTo(25);
		assertThat(result).bodyJson()
			.extractingPath("$.areaUnits[*].code")
			.asArray()
			.containsExactly("ACRE", "HECTARE", "PERCH", "SQ_M");
		assertThat(result).bodyJson().extractingPath("$.areaUnits[1].toSquareMetres").isEqualTo(10000.0);
	}

	@Test
	void aDeactivatedDistrictIsListedButNotAcceptedForNewChoices() {
		long farm = this.data.farm(this.me, "Old Farm");
		this.jdbc.update("update districts set is_active = false where id in (4, 7)");
		try {
			MvcTestResult options = get("/api/farms/form-options", this.me);
			assertThat(options).bodyJson().extractingPath("$.districts[3].active").isEqualTo(false);
			assertThat(options).bodyJson().extractingPath("$.districts[0].active").isEqualTo(true);

			// A new farm, or moving a farm to it, is refused
			assertThat(send("POST", FARMS, GOOD, this.me)).hasStatus(HttpStatus.BAD_REQUEST);
			assertThat(send("PUT", FARMS + "/" + farm, """
					{"name": "Old Farm", "districtId": 7}
					""", this.me)).hasStatus(HttpStatus.BAD_REQUEST);

			// A farm that already has it keeps it when only the name changes
			assertThat(send("PUT", FARMS + "/" + farm, """
					{"name": "Renamed Farm", "districtId": 4}
					""", this.me)).hasStatus(HttpStatus.OK);
		}
		finally {
			this.jdbc.update("update districts set is_active = true");
		}
	}

	private MvcTestResult get(String uri, long userId) {
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(userId, "FARMER")).exchange();
	}

	private MvcTestResult send(String method, String uri, String body, long userId) {
		return this.mvc.method(HttpMethod.valueOf(method))
			.uri(uri)
			.header(HttpHeaders.AUTHORIZATION, bearer(userId, "FARMER"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private String bearer(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

}
