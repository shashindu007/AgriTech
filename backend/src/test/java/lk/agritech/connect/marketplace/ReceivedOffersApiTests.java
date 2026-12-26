package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.util.Set;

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
 * A farmer compares the open offers on a listing (ATC-065): real tokens, the whole
 * security filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ReceivedOffersApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		long cycleId = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 40, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from verification_requests");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri("/api/marketplace/listings/1/offers").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersSeeOffersOnAListing(String role) {
		assertThat(offers(this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void anotherFarmerGets404() {
		offer("150", "20", "3000");

		assertThat(offers(this.farms.farmer(), "FARMER")).hasStatus(HttpStatus.NOT_FOUND)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Listing not found.");
	}

	@Test
	void theFarmerSeesTheListingAndTheTermsOfAnOffer() {
		long id = offer("150.50", "20.5", "3085.25");

		MvcTestResult result = offers(this.farmer, "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.listing.id").isEqualTo((int) this.listing);
		assertThat(result).bodyJson().extractingPath("$.listing.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.listing.quantityAvailable").isEqualTo(40.0);
		assertThat(result).bodyJson().extractingPath("$.listing.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.offers[0].id").isEqualTo((int) id);
		assertThat(result).bodyJson().extractingPath("$.offers[0].pricePerUnit").isEqualTo(150.5);
		assertThat(result).bodyJson().extractingPath("$.offers[0].quantity").isEqualTo(20.5);
		assertThat(result).bodyJson().extractingPath("$.offers[0].totalValue").isEqualTo(3085.25);
		assertThat(result).bodyJson().extractingPath("$.offers[0].expiresAt").isEqualTo("2099-01-31T18:29:59Z");
		assertThat(result).bodyJson().extractingPath("$.offers[0].notes").isEqualTo("Test notes");
	}

	@Test
	void theAnswerDoesNotSayWhoTheBuyerIs() {
		offer("150", "20", "3000");

		assertThat(offers(this.farmer, "FARMER")).bodyJson()
			.extractingPath("$.offers[0]")
			.asMap()
			.containsOnlyKeys("id", "number", "pricePerUnit", "quantity", "totalValue", "expiresAt", "notes",
					"revisionNo", "buyerVerified");
	}

	@Test
	void onlyAnApprovedBuyerIsShownAsVerified() {
		long waiting = offer("100", "20", "2000");
		long verified = offer("150", "20", "3000");
		askToBeVerified(waiting, "PENDING");
		askToBeVerified(verified, "APPROVED");

		MvcTestResult result = offers(this.farmer, "FARMER");

		assertThat(result).bodyJson().extractingPath("$.offers[0].buyerVerified").isEqualTo(true);
		assertThat(result).bodyJson().extractingPath("$.offers[1].buyerVerified").isEqualTo(false);
	}

	private void askToBeVerified(long offerId, String status) {
		this.jdbc.update("""
				insert into verification_requests (user_id, role_id, status, decided_at)
				select o.buyer_id, r.id, ?, case when ? = 'PENDING' then null else now() end
				from offers o cross join roles r where o.id = ? and r.code = 'BUYER'
				""", status, status, offerId);
	}

	@Test
	void theHighestTotalIsFirstAndTheOlderOneWhenTwoAreEqual() {
		long low = offer("200", "10", "2000");
		long first = offer("150", "20", "3000");
		long second = offer("100", "30", "3000");

		assertThat(offers(this.farmer, "FARMER")).bodyJson()
			.extractingPath("$.offers[*].id")
			.asArray()
			.containsExactly((int) first, (int) second, (int) low);
	}

	@ParameterizedTest
	@ValueSource(strings = { "ACCEPTED", "REJECTED", "EXPIRED", "WITHDRAWN" })
	void onlyOpenOffersAreShownAndTheyKeepTheirNumbers(String status) {
		long closed = offer("300", "20", "6000");
		offer("150", "20", "3000");
		long over = offer("250", "20", "5000");
		this.jdbc.update("update offers set status = ? where id = ?", status, closed);
		this.jdbc.update("update offers set expires_at = now() - interval '1 minute' where id = ?", over);

		assertThat(offers(this.farmer, "FARMER")).bodyJson()
			.extractingPath("$.offers[*].number")
			.asArray()
			.containsExactly(2);
	}

	@Test
	void aListingWithoutOffersHasAnEmptyList() {
		MvcTestResult result = offers(this.farmer, "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.offers").asArray().isEmpty();
	}

	/** An offer of a new buyer that is open until the end of January 2099. */
	private long offer(String price, String quantity, String total) {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, notes)
				values (?, ?, ?, ?, ?, timestamptz '2099-01-31 18:29:59Z', 'Test notes') returning id
				""", Long.class, this.listing, this.farms.farmer(), new BigDecimal(price), new BigDecimal(quantity),
				new BigDecimal(total));
	}

	private MvcTestResult offers(long userId, String role) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		return this.mvc.get()
			.uri("/api/marketplace/listings/" + this.listing + "/offers")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.exchange();
	}

}
