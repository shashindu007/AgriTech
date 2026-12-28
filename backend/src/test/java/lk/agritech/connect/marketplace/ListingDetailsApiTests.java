package lk.agritech.connect.marketplace;

import java.io.UnsupportedEncodingException;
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
 * One listing for buyers (ATC-059): real tokens, the whole security filter chain and a
 * real database. Listings and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ListingDetailsApiTests {

	private static final String LISTINGS = "/api/marketplace/listings/";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private int beans;

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		long plot = this.farms.plot(this.farms.farm(this.farmer, "Secret Farm"), "Secret Field");
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		long cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plot, this.beans);
		// 60 kg in Kandy
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycle, this.beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from verification_requests");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crop_varieties");
		this.jdbc.update("delete from quality_grades where code = 'T1'");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri(LISTINGS + this.listing).exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@CsvSource({ "BUYER, 200", "FARMER, 200", "ADMIN, 200", "DEALER, 403", "OFFICER, 403" })
	void buyersFarmersAndAdministratorsSeeTheDetails(String role, int status) {
		assertThat(open(this.listing, role)).hasStatus(status);
	}

	@Test
	void showsEverythingTheFarmerFilledIn() {
		int green = this.jdbc.queryForObject(
				"insert into crop_varieties (crop_id, name) values (?, 'Test Green') returning id", Integer.class,
				this.beans);
		int grade = this.jdbc.queryForObject("insert into quality_grades (crop_id, code) values (?, 'T1') returning id",
				Integer.class, this.beans);
		this.jdbc.update("""
				update produce_listings set variety_id = ?, grade_id = ?, quantity_available = 45, min_order_qty = 10,
				                            asking_price_per_unit = 180.50, delivery_option = 'BOTH'
				""", green, grade);

		MvcTestResult result = open(this.listing, "BUYER");

		assertThat(result).hasStatusOk();
		assertThat(json(result)).containsEntry("id", (int) this.listing)
			.containsEntry("listingKind", "PLANNED")
			.containsEntry("gradeCode", "T1")
			.containsEntry("quantityAvailable", 45.0)
			.containsEntry("minOrderQuantity", 10.0)
			.containsEntry("unitKind", "WEIGHT")
			.containsEntry("readyDate", "2099-03-01")
			.containsEntry("askingPricePerUnit", 180.5)
			.containsEntry("deliveryOption", "BOTH");
		assertThat(result).bodyJson().extractingPath("$.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.variety.nameEn").isEqualTo("Test Green");
		assertThat(result).bodyJson().extractingPath("$.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.district.nameEn").isEqualTo("Kandy");
	}

	@Test
	void whatTheFarmerLeftOutIsEmpty() {
		assertThat(json(open(this.listing, "BUYER"))).containsEntry("variety", null)
			.containsEntry("gradeCode", null)
			.containsEntry("minOrderQuantity", null)
			.containsEntry("askingPricePerUnit", null)
			.containsEntry("deliveryOption", null);
	}

	@Test
	void theSmallestQuantityIsNeverMoreThanWhatIsLeft() {
		this.jdbc.update("update produce_listings set quantity_available = 5, min_order_qty = 10");

		assertThat(json(open(this.listing, "BUYER"))).containsEntry("minOrderQuantity", 5.0);
	}

	/** Only an approved request of the farmer role counts (ATC-060). */
	@ParameterizedTest
	@CsvSource({ "FARMER, APPROVED, true", "FARMER, PENDING, false", "FARMER, REJECTED, false",
			"FARMER, REMOVED, false", "BUYER, APPROVED, false" })
	void saysWhetherTheSellerIsVerified(String role, String status, boolean verified) {
		assertThat(json(open(this.listing, "BUYER"))).containsEntry("sellerVerified", false);
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, reason, decided_at)
				select ?, id, ?, 'Test reason', case when ? = 'PENDING' then null else now() end
				from roles where code = ?
				""", this.farmer, status, status, role);

		assertThat(json(open(this.listing, "BUYER"))).containsEntry("sellerVerified", verified);
	}

	@Test
	void doesNotSayWhoseItIs() {
		MvcTestResult result = open(this.listing, "BUYER");

		// A new field here must be safe for every buyer to see
		assertThat(json(result)).containsOnlyKeys("id", "listingKind", "crop", "variety", "gradeCode",
				"quantityAvailable", "minOrderQuantity", "unit", "unitKind", "readyDate", "district",
				"askingPricePerUnit", "deliveryOption", "photoUrls", "sellerVerified");
		assertThat(result).bodyText().doesNotContain("Secret");
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "PAUSED", "SOLD_OUT", "CLOSED", "REMOVED" })
	void aListingThatIsNotForSaleIsNotFound(String status) {
		this.jdbc.update("update produce_listings set status = ?", status);

		assertThat(open(this.listing, "BUYER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(open(this.listing, "FARMER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void aListingWithNothingLeftIsNotFound() {
		this.jdbc.update("update produce_listings set quantity_available = 0");

		assertThat(open(this.listing, "BUYER")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void anUnknownListingIsNotFound() {
		assertThat(open(this.listing + 1000, "BUYER")).hasStatus(HttpStatus.NOT_FOUND)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Listing not found.");
	}

	private MvcTestResult open(long id, String role) {
		String token = this.issuer.issue(this.farmer, Set.of(role)).value();
		return this.mvc.get().uri(LISTINGS + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
	}

	private static Map<String, Object> json(MvcTestResult result) {
		try {
			return JsonPath.read(result.getResponse().getContentAsString(), "$");
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
