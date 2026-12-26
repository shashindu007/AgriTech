package lk.agritech.connect.marketplace;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.marketplace.internal.job.OfferExpiryJob;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
 * Who hears what about an offer (ATC-069): the real requests, and the notifications they
 * leave in a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class OfferNotificationsTests {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final LocalDate today = LocalDate.now(SRI_LANKA);

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private OfferExpiryJob job;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long listing;

	private long offer;

	@BeforeEach
	void createOffer() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		int beans = this.jdbc.queryForObject("""
				insert into crops (name_en, name_si, category) values ('Test Beans', 'Test Bonchi', 'VEGETABLE')
				returning id
				""", Integer.class);
		long cycleId = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
		this.offer = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at)
				values (?, ?, 150, 20, 3000, ?) returning id
				""", Long.class, this.listing, this.buyer,
				this.today.atTime(LocalTime.of(23, 59, 59)).atZone(SRI_LANKA).toOffsetDateTime());
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from order_status_history");
		this.jdbc.update("delete from orders");
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		// Takes their notifications along
		this.farms.deleteAll();
	}

	@Test
	void theFarmerHearsAboutANewOffer() {
		long otherBuyer = this.farms.farmer();

		assertThat(send(HttpMethod.POST, "/listings/" + this.listing + "/offers", otherBuyer, "BUYER", offer(150, 1)))
			.hasStatus(HttpStatus.CREATED);

		assertThat(resultsOf(this.farmer)).containsExactly("SUBMITTED");
		assertThat(linksOf(this.farmer)).containsExactly("/market/listings/" + this.listing + "/offers");
		assertThat(resultsOf(otherBuyer)).isEmpty();
	}

	@Test
	void theTextCanNameTheCropAndNeverSaysWhoTheOtherSideIs() {
		withdraw();

		assertThat(this.jdbc.queryForList("select params::text from notifications", String.class)).singleElement()
			.asString()
			.contains("Test Beans", "Test Bonchi")
			.doesNotContain("Test Farmer", "example.com");
	}

	@Test
	void theFarmerHearsAboutEveryChange() {
		assertThat(change(offer(160, 1))).hasStatusOk();
		assertThat(change(offer(170, 2))).hasStatusOk();

		assertThat(resultsOf(this.farmer)).containsExactly("UPDATED", "UPDATED");
		assertThat(linksOf(this.farmer)).containsOnly("/market/listings/" + this.listing + "/offers");
		assertThat(resultsOf(this.buyer)).isEmpty();
	}

	@Test
	void theFarmerHearsThatTheOfferIsGone() {
		withdraw();

		assertThat(resultsOf(this.farmer)).containsExactly("WITHDRAWN");
		assertThat(linksOf(this.farmer)).containsExactly("/market/listings/" + this.listing + "/offers");
		assertThat(resultsOf(this.buyer)).isEmpty();
	}

	@Test
	void theBuyerHearsThatTheOfferIsAcceptedAndCanOpenTheOrder() {
		assertThat(answer("accept", 1)).hasStatusOk();

		long order = this.jdbc.queryForObject("select id from orders", Long.class);
		assertThat(resultsOf(this.buyer)).containsExactly("ACCEPTED");
		assertThat(linksOf(this.buyer)).containsExactly("/market/orders/" + order);
		assertThat(resultsOf(this.farmer)).isEmpty();
	}

	@Test
	void theBuyerHearsThatTheOfferIsRejected() {
		assertThat(answer("reject", 1)).hasStatusOk();

		assertThat(resultsOf(this.buyer)).containsExactly("REJECTED");
		assertThat(linksOf(this.buyer)).containsExactly("/market/offers?status=REJECTED");
		assertThat(resultsOf(this.farmer)).isEmpty();
	}

	@Test
	void bothHearOnceThatTheOfferEndsToday() {
		this.job.tellEndingToday();
		this.job.tellEndingToday();

		assertThat(resultsOf(this.farmer)).containsExactly("ENDS_TODAY_FARMER");
		assertThat(linksOf(this.farmer)).containsExactly("/market/listings/" + this.listing + "/offers");
		assertThat(resultsOf(this.buyer)).containsExactly("ENDS_TODAY_BUYER");
		assertThat(linksOf(this.buyer)).containsExactly("/market/offers");
	}

	@Test
	void bothHearAgainWhenTheOfferGotALaterLastDay() {
		this.job.tellEndingToday();
		this.jdbc.update("update offers set expires_at = expires_at - interval '1 second'");

		this.job.tellEndingToday();

		assertThat(resultsOf(this.farmer)).hasSize(2);
		assertThat(resultsOf(this.buyer)).hasSize(2);
	}

	@Test
	void nobodyHearsAboutAnAnswerThatWasNotSaved() {
		assertThat(answer("accept", 7)).hasStatus(HttpStatus.CONFLICT);

		assertThat(this.jdbc.queryForObject("select count(*) from notifications", Integer.class)).isZero();
	}

	private List<String> resultsOf(long userId) {
		return this.jdbc.queryForList("""
				select params ->> 'result' from notifications where user_id = ? and type = 'OFFER_UPDATE' order by id
				""", String.class, userId);
	}

	private List<String> linksOf(long userId) {
		return this.jdbc.queryForList("select link from notifications where user_id = ? order by id", String.class,
				userId);
	}

	private void withdraw() {
		assertThat(send(HttpMethod.POST, "/offers/" + this.offer + "/withdraw", this.buyer, "BUYER", null))
			.hasStatusOk();
	}

	private MvcTestResult change(String body) {
		return send(HttpMethod.PUT, "/offers/" + this.offer, this.buyer, "BUYER", body);
	}

	private MvcTestResult answer(String answer, int revisionNo) {
		return send(HttpMethod.POST, "/offers/" + this.offer + "/" + answer, this.farmer, "FARMER",
				"{ \"revisionNo\": " + revisionNo + " }");
	}

	private String offer(int price, int revisionNo) {
		return """
				{ "pricePerUnit": %d, "quantity": 20, "lastDay": "%s", "revisionNo": %d }
				""".formatted(price, this.today, revisionNo);
	}

	private MvcTestResult send(HttpMethod method, String path, long userId, String role, String body) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		MockMvcTester.MockMvcRequestBuilder request = this.mvc.method(method)
			.uri("/api/marketplace" + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

}
