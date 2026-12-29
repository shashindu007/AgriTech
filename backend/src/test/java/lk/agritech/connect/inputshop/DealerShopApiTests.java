package lk.agritech.connect.inputshop;

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/** The shop of an agro-dealer (ATC-077). Made-up dealers and places only. */
@IntegrationTest
@AutoConfigureMockMvc
class DealerShopApiTests {

	private static final String MINE = "/api/inputshop/dealer-profile";

	private static final String GOOD = """
			{"description": " Seeds and tools. ", "address": "12 Test Street, Test Town", "phone": "077 123 4567",
			 "openingHours": "Monday to Saturday, 8 to 5", "location": {"latitude": 7.29063, "longitude": 80.63372811}}
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private long dealer;

	private long farmer;

	@BeforeEach
	void createPeople() {
		deleteAll();
		this.dealer = dealer("Test Agro", "APPROVED");
		this.farmer = user("Test Farmer");
	}

	@AfterEach
	void deleteAll() {
		for (String table : List.of("dealer_shops", "verification_requests", "dealer_profiles", "user_roles",
				"users")) {
			this.jdbc.update("delete from " + table);
		}
	}

	@Test
	void aNewDealerSeesTheApprovedBusinessAndNoShopYet() {
		MvcTestResult mine = mine(this.dealer);

		assertThat(mine).hasStatusOk();
		assertThat(mine).bodyJson().extractingPath("$.business.name").isEqualTo("Test Agro");
		assertThat(mine).bodyJson().extractingPath("$.business.district.nameEn").isEqualTo("Colombo");
		assertThat(mine).bodyJson().extractingPath("$.shop").isNull();
		assertThat(shopFor(this.farmer, this.dealer)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void aFarmerSeesTheSavedShopButNoPrivateDetails() throws UnsupportedEncodingException {
		assertThat(save(this.dealer, GOOD)).hasStatusOk();

		MvcTestResult shop = shopFor(this.farmer, this.dealer);

		assertThat(shop).hasStatusOk();
		assertThat(shop).bodyJson().extractingPath("$.business.name").isEqualTo("Test Agro");
		assertThat(shop).bodyJson().extractingPath("$.shop.description").isEqualTo("Seeds and tools.");
		assertThat(shop).bodyJson().extractingPath("$.shop.phone").isEqualTo("+94771234567");
		assertThat(shop).bodyJson().extractingPath("$.shop.openingHours").isEqualTo("Monday to Saturday, 8 to 5");
		String body = shop.getResponse().getContentAsString();
		assertThat(JsonPath.<Number>read(body, "$.shop.location.latitude").doubleValue()).isEqualTo(7.29063);
		assertThat(JsonPath.<Number>read(body, "$.shop.location.longitude").doubleValue()).isEqualTo(80.633728);
		// The number and the details of the application are for administrators only
		assertThat(body).doesNotContain("REG-1", "+94710000000", "@example.com");
	}

	@Test
	void savingAgainChangesTheSameShopAndClearsWhatWasLeftOut() {
		save(this.dealer, GOOD);

		MvcTestResult saved = save(this.dealer, """
				{"address": "14 Test Street", "phone": "0711111111", "description": "  "}""");

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.shop.address").isEqualTo("14 Test Street");
		assertThat(saved).bodyJson().extractingPath("$.shop.description").isNull();
		assertThat(saved).bodyJson().extractingPath("$.shop.location").isNull();
		assertThat(this.jdbc.queryForObject("select count(*) from dealer_shops", Integer.class)).isOne();
	}

	@Test
	void aDealerChangesOnlyTheirOwnShop() {
		long other = dealer("Other Agro", "APPROVED");
		save(this.dealer, GOOD);

		save(other, GOOD.replace("12 Test Street", "99 Other Street"));

		assertThat(mine(this.dealer)).bodyJson()
			.extractingPath("$.shop.address")
			.isEqualTo("12 Test Street, Test Town");
		assertThat(mine(other)).bodyJson().extractingPath("$.shop.address").isEqualTo("99 Other Street, Test Town");
	}

	@ParameterizedTest
	@ValueSource(strings = { "PENDING", "REJECTED", "REMOVED" })
	void aDealerWhoIsNotApprovedNowCanPrepareTheShopButNobodySeesIt(String status) {
		long waiting = dealer("Waiting Agro", status);

		MvcTestResult saved = save(waiting, GOOD);

		assertThat(saved).hasStatusOk();
		assertThat(saved).bodyJson().extractingPath("$.business").isNull();
		assertThat(shopFor(this.farmer, waiting)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void theShopOfASuspendedDealerIsHidden() {
		save(this.dealer, GOOD);
		this.jdbc.update("update users set status = 'SUSPENDED' where id = ?", this.dealer);

		assertThat(shopFor(this.farmer, this.dealer)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void someoneWhoIsNoDealerHasNoShop() {
		assertThat(shopFor(this.dealer, this.farmer)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(shopFor(this.dealer, 999_999)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void onlyADealerHasAnOwnShopAndNobodySeesOneWithoutSigningIn() {
		assertThat(this.mvc.get().uri(MINE).header(HttpHeaders.AUTHORIZATION, token(this.farmer, "FARMER")).exchange())
			.hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.put()
			.uri(MINE)
			.header(HttpHeaders.AUTHORIZATION, token(this.farmer, "FARMER"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(GOOD)
			.exchange()).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(this.mvc.get().uri("/api/inputshop/dealers/" + this.dealer).exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			"address": "12 Test Street, Test Town" | "address": " "         | address
			"phone": "077 123 4567"                | "phone": "12345"       | phone
			"phone": "077 123 4567"                | "phone": null          | phone
			"latitude": 7.29063                    | "latitude": 80.6       | location.latitude
			"longitude": 80.63372811               | "longitude": null      | location.longitude
			"address": "12 Test Street, Test Town" | "address": "A\\u0000B" | address
			" Seeds and tools. "                   | "A\\u0000B"            | description
			""")
	void aWrongFieldIsNamed(String good, String wrong, String field) {
		MvcTestResult refused = save(this.dealer, GOOD.replace(good, wrong));

		assertThat(refused).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(refused).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
		assertThat(this.jdbc.queryForObject("select count(*) from dealer_shops", Integer.class)).isZero();
	}

	@Test
	void aTextThatIsTooLongIsRefused() {
		assertThat(save(this.dealer, GOOD.replace("Seeds and tools.", "x".repeat(1001))))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(save(this.dealer, GOOD.replace("12 Test Street", "x".repeat(200))))
			.hasStatus(HttpStatus.BAD_REQUEST);
	}

	private MvcTestResult mine(long userId) {
		return this.mvc.get().uri(MINE).header(HttpHeaders.AUTHORIZATION, token(userId, "DEALER")).exchange();
	}

	private MvcTestResult save(long userId, String body) {
		return this.mvc.put()
			.uri(MINE)
			.header(HttpHeaders.AUTHORIZATION, token(userId, "DEALER"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private MvcTestResult shopFor(long userId, long dealerId) {
		return this.mvc.get()
			.uri("/api/inputshop/dealers/" + dealerId)
			.header(HttpHeaders.AUTHORIZATION, token(userId, "FARMER"))
			.exchange();
	}

	private String token(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

	private long user(String name) {
		return this.jdbc.queryForObject("""
				insert into users (full_name, email, password_hash)
				values (?, ?, 'test') returning id
				""", Long.class, name, name.replace(" ", ".").toLowerCase() + "@example.com");
	}

	private long dealer(String business, String status) {
		long id = user(business);
		this.jdbc.update("""
				insert into dealer_profiles (user_id, business_name, registration_number, district_id, contact_phone)
				values (?, ?, 'REG-1', 1, '+94710000000')
				""", id, business);
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at, reason)
				select ?, id, ?, case when ? <> 'PENDING' then now() end,
				       case when ? in ('REJECTED', 'REMOVED') then 'Test reason' end
				from roles where code = 'DEALER'
				""", id, status, status, status);
		return id;
	}

}
