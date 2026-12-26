package lk.agritech.connect.marketplace;

import java.util.Set;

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
 * A buyer sees all the own offers by status (ATC-073): real tokens, the whole security
 * filter chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class MyOffersApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private int beans;

	private long cycle;

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		this.cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, this.beans);
		this.listing = listing();
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri("/api/marketplace/offers/mine").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "DEALER", "OFFICER", "ADMIN" })
	void onlyBuyersHaveOffers(String role) {
		assertThat(mine(this.buyer, role, "")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aBuyerWithoutOffersGetsAnEmptyListAndZeros() {
		MvcTestResult result = mine("");

		assertIds(result);
		assertCounts(result, 0, 0, 0, 0, 0);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(0);
	}

	@Test
	void anOfferSaysWhatItIsAboutButNotWhoTheFarmerIs() {
		long offer = offer(this.listing, this.buyer, "PENDING", "3 days");
		this.jdbc.update("update offers set notes = 'On Monday'");

		MvcTestResult result = mine("");

		assertIds(result, offer);
		assertThat(result).bodyJson().extractingPath("$.items[0].listingId").isEqualTo((int) this.listing);
		assertThat(result).bodyJson().extractingPath("$.items[0].crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.items[0].variety").isNull();
		assertThat(result).bodyJson().extractingPath("$.items[0].district.nameEn").isEqualTo("Kandy");
		assertThat(result).bodyJson().extractingPath("$.items[0].pricePerUnit").isEqualTo(150.0);
		assertThat(result).bodyJson().extractingPath("$.items[0].quantity").isEqualTo(20.0);
		assertThat(result).bodyJson().extractingPath("$.items[0].unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.items[0].totalValue").isEqualTo(3000.0);
		assertThat(result).bodyJson().extractingPath("$.items[0].notes").isEqualTo("On Monday");
		assertThat(result).bodyJson().extractingPath("$.items[0].status").isEqualTo("PENDING");
		assertThat(result).bodyJson().extractingPath("$.items[0].listingForSale").isEqualTo(true);
		assertThat(result).bodyText().doesNotContainIgnoringCase("farmer");
	}

	@Test
	void everyStatusHasItsOwnListAndCount() {
		long pending = offer(this.listing, this.buyer, "PENDING", "3 days");
		long accepted = offer(this.listing, this.buyer, "ACCEPTED", "3 days");
		long rejected = offer(this.listing, this.buyer, "REJECTED", "3 days");
		long expired = offer(this.listing, this.buyer, "EXPIRED", "-3 days");
		long withdrawn = offer(this.listing, this.buyer, "WITHDRAWN", "3 days");
		long withdrawnLater = offer(this.listing, this.buyer, "WITHDRAWN", "3 days");

		assertIds(mine("?status=PENDING"), pending);
		assertIds(mine("?status=ACCEPTED"), accepted);
		assertIds(mine("?status=REJECTED"), rejected);
		assertIds(mine("?status=EXPIRED"), expired);
		assertIds(mine("?status=WITHDRAWN"), withdrawnLater, withdrawn);
		assertCounts(mine("?status=REJECTED"), 1, 1, 1, 1, 2);
	}

	@Test
	void anOpenOfferWhoseTimeIsOverIsExpired() {
		long offer = offer(this.listing, this.buyer, "PENDING", "-1 minute");

		assertIds(mine("?status=PENDING"));
		MvcTestResult result = mine("?status=EXPIRED");
		assertIds(result, offer);
		assertCounts(result, 0, 0, 0, 1, 0);
		assertThat(result).bodyJson().extractingPath("$.items[0].status").isEqualTo("EXPIRED");
		assertThat(result).bodyJson().extractingPath("$.items[0].endsSoon").isEqualTo(false);
		assertThat(result).bodyJson().extractingPath("$.items[0].canOfferAgain").isEqualTo(true);
	}

	@Test
	void anotherBuyerSeesNothingOfIt() {
		offer(this.listing, this.buyer, "PENDING", "3 days");
		long other = this.farms.farmer();
		long own = offer(this.listing, other, "REJECTED", "3 days");

		MvcTestResult result = mine(other, "BUYER", "?status=REJECTED");
		assertIds(result, own);
		assertCounts(result, 0, 0, 1, 0, 0);
		// The open offer of someone else does not stop this buyer
		assertThat(result).bodyJson().extractingPath("$.items[0].canOfferAgain").isEqualTo(true);
	}

	@ParameterizedTest
	@CsvSource({ "PAUSED, 60", "SOLD_OUT, 0", "CLOSED, 60", "REMOVED, 60" })
	void offersStayWhenTheListingIsNotForSale(String status, int left) {
		long pending = offer(this.listing, this.buyer, "PENDING", "3 days");
		long rejected = offer(this.listing, this.buyer, "REJECTED", "3 days");
		this.jdbc.update("update produce_listings set status = ?, quantity_available = ?", status, left);

		MvcTestResult open = mine("");
		assertIds(open, pending);
		assertThat(open).bodyJson().extractingPath("$.items[0].listingForSale").isEqualTo(false);
		this.jdbc.update("delete from offers where id = ?", pending);
		MvcTestResult closed = mine("?status=REJECTED");
		assertIds(closed, rejected);
		assertThat(closed).bodyJson().extractingPath("$.items[0].canOfferAgain").isEqualTo(false);
	}

	@ParameterizedTest
	@CsvSource({ "23 hours 55 minutes, true", "24 hours 5 minutes, false" })
	void anOfferEndsSoonInItsLast24Hours(String left, boolean soon) {
		offer(this.listing, this.buyer, "PENDING", left);

		assertThat(mine("")).bodyJson().extractingPath("$.items[0].endsSoon").isEqualTo(soon);
	}

	@ParameterizedTest
	@CsvSource({ "ACCEPTED, false", "REJECTED, true", "EXPIRED, true", "WITHDRAWN, true" })
	void aNewOfferIsPossibleAfterOneThatEndedWithoutASale(String status, boolean possible) {
		offer(this.listing, this.buyer, status, "3 days");

		assertThat(mine("?status=" + status)).bodyJson().extractingPath("$.items[0].canOfferAgain").isEqualTo(possible);
	}

	@Test
	void noNewOfferWhenAnotherOneIsOpen() {
		offer(this.listing, this.buyer, "REJECTED", "3 days");
		offer(this.listing, this.buyer, "PENDING", "3 days");

		assertThat(mine("?status=REJECTED")).bodyJson().extractingPath("$.items[0].canOfferAgain").isEqualTo(false);
		assertThat(mine("")).bodyJson().extractingPath("$.items[0].canOfferAgain").isEqualTo(false);
	}

	@Test
	void theNewestOffersComeFirstPageByPage() {
		long first = offer(this.listing, this.buyer, "PENDING", "3 days");
		long second = offer(listing(), this.buyer, "PENDING", "3 days");
		long third = offer(listing(), this.buyer, "PENDING", "3 days");
		this.jdbc.update("update offers set created_at = now() + interval '1 hour' where id = ?", first);

		MvcTestResult result = mine("?size=2");
		assertIds(result, first, third);
		assertThat(result).bodyJson().extractingPath("$.totalItems").isEqualTo(3);
		assertThat(result).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
		assertIds(mine("?size=2&page=1"), second);
		assertIds(mine("?size=2&page=2"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "?status=OPEN", "?page=-1", "?size=0", "?size=101" })
	void aWrongQuestionIs400(String question) {
		assertThat(mine(question)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	private static void assertIds(MvcTestResult result, long... ids) {
		assertThat(result).hasStatusOk();
		Object[] expected = new Object[ids.length];
		for (int i = 0; i < ids.length; i++) {
			expected[i] = (int) ids[i];
		}
		assertThat(result).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(expected);
	}

	private static void assertCounts(MvcTestResult result, int pending, int accepted, int rejected, int expired,
			int withdrawn) {
		assertThat(result).bodyJson()
			.extractingPath("$.counts[*].status")
			.asArray()
			.containsExactly("PENDING", "ACCEPTED", "REJECTED", "EXPIRED", "WITHDRAWN");
		assertThat(result).bodyJson()
			.extractingPath("$.counts[*].count")
			.asArray()
			.containsExactly(pending, accepted, rejected, expired, withdrawn);
	}

	private long listing() {
		return this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, this.cycle, this.beans);
	}

	/** An offer of Rs 150 for 20 kg. */
	private long offer(long listingId, long buyerId, String status, String timeLeft) {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 150, 20, 3000, now() + cast(? as interval), ?) returning id
				""", Long.class, listingId, buyerId, timeLeft, status);
	}

	private MvcTestResult mine(String question) {
		return mine(this.buyer, "BUYER", question);
	}

	private MvcTestResult mine(long userId, String role, String question) {
		return this.mvc.get()
			.uri("/api/marketplace/offers/mine" + question)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value())
			.exchange();
	}

}
