package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.marketplace.events.OfferAccepted;
import lk.agritech.connect.marketplace.events.OfferRejected;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A farmer accepts or rejects an offer (ATC-066): real tokens, the whole security filter
 * chain and a real database, because the row locks are the point. The listing has 60 kg,
 * and the first buyer offers Rs 150.50 for 40 kg. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class AcceptOfferApiTests {

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ApplicationEvents events;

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
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		long cycleId = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
		this.offer = offerOf(this.buyer, "40");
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
		this.farms.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { "accept", "reject" })
	void noTokenIs401(String answer) {
		assertThat(this.mvc.post().uri("/api/marketplace/offers/1/" + answer).exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersAnswerOffers(String role) {
		assertThat(answer("accept", this.offer, this.farmer, role, 1)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(answer("reject", this.offer, this.farmer, role, 1)).hasStatus(HttpStatus.FORBIDDEN);
		assertNothingChanged();
	}

	@Test
	void onlyTheOwnerOfTheListingAnswers() {
		long other = this.farms.farmer();

		for (String answer : List.of("accept", "reject")) {
			assertThat(answer(answer, this.offer, other, "FARMER", 1)).hasStatus(HttpStatus.NOT_FOUND)
				.bodyJson()
				.extractingPath("$.detail")
				.isEqualTo("Offer not found.");
		}
		assertNothingChanged();
	}

	@Test
	void acceptingTakesTheQuantityAndMakesTheOrder() {
		MvcTestResult result = accept(this.offer);

		long orderId = this.jdbc.queryForObject("select id from orders", Long.class);
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo((int) this.offer);
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACCEPTED");
		assertThat(result).bodyJson().extractingPath("$.orderId").isEqualTo((int) orderId);
		assertThat(status(this.offer)).isEqualTo("ACCEPTED");
		assertThat(available()).isEqualByComparingTo("20");
		assertThat(this.jdbc.queryForMap("select * from orders")).containsEntry("offer_id", this.offer)
			.containsEntry("listing_id", this.listing)
			.containsEntry("farmer_id", this.farmer)
			.containsEntry("buyer_id", this.buyer)
			.containsEntry("quantity", new BigDecimal("40.000"))
			.containsEntry("unit_id", 5)
			.containsEntry("unit_price_lkr", new BigDecimal("150.50"))
			.containsEntry("total_amount_lkr", new BigDecimal("6020.00"))
			.containsEntry("collection_terms", "Test pickup")
			.containsEntry("status", "OFFER_ACCEPTED")
			.containsEntry("completed_at", null);
	}

	@Test
	void theHistoryOfTheOrderStartsWithTheFarmer() {
		accept(this.offer);

		Map<String, Object> first = this.jdbc
			.queryForMap("select h.* from order_status_history h join orders o on o.id = h.order_id");
		assertThat(first).containsEntry("from_status", null)
			.containsEntry("to_status", "OFFER_ACCEPTED")
			.containsEntry("changed_by", this.farmer);
		assertThat(first.get("changed_at")).isNotNull();
	}

	@Test
	void theOtherModulesHearThatTheOfferIsAccepted() {
		accept(this.offer);

		long orderId = this.jdbc.queryForObject("select id from orders", Long.class);
		assertThat(this.events.stream(OfferAccepted.class))
			.containsExactly(new OfferAccepted(this.offer, this.listing, this.farmer, this.buyer, orderId));
	}

	@Test
	void sellingEverythingMakesTheListingSoldOut() {
		long all = offerOf(this.farms.farmer(), "60");

		assertThat(accept(all)).hasStatusOk();

		assertThat(available()).isEqualByComparingTo("0");
		assertThat(listingStatus()).isEqualTo("SOLD_OUT");
	}

	@Test
	void aPausedListingCanStillSellToAnOfferThatWasAlreadyThere() {
		this.jdbc.update("update produce_listings set status = 'PAUSED'");

		assertThat(accept(this.offer)).hasStatusOk();
	}

	@ParameterizedTest
	@ValueSource(strings = { "CLOSED", "REMOVED" })
	void nothingIsSoldFromAListingThatIsNotForSale(String status) {
		this.jdbc.update("update produce_listings set status = ?", status);

		assertThat(accept(this.offer)).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.code")
			.isEqualTo("CONFLICT");
		assertNothingChanged();
	}

	@Test
	void anOfferForMoreThanWhatIsLeftIsNotAccepted() {
		long second = offerOf(this.farms.farmer(), "30");
		assertThat(accept(this.offer)).hasStatusOk();

		assertThat(accept(second)).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Only 20 Kilogram of this listing is left.");
		assertThat(status(second)).isEqualTo("PENDING");
		assertThat(available()).isEqualByComparingTo("20");
		assertThat(orders()).isOne();
	}

	@Test
	void rejectingClosesTheOfferAndKeepsTheProduce() {
		MvcTestResult result = reject(this.offer);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("REJECTED");
		assertThat(result).bodyJson().extractingPath("$.orderId").isNull();
		assertThat(status(this.offer)).isEqualTo("REJECTED");
		assertThat(available()).isEqualByComparingTo("60");
		assertThat(orders()).isZero();
		assertThat(this.events.stream(OfferRejected.class))
			.containsExactly(new OfferRejected(this.offer, this.listing, this.farmer, this.buyer));
	}

	@Test
	void anOfferCanBeRejectedAlsoWhenTheListingIsClosed() {
		this.jdbc.update("update produce_listings set status = 'CLOSED'");

		assertThat(reject(this.offer)).hasStatusOk();
	}

	@ParameterizedTest
	@CsvSource({ "accept, ACCEPTED", "accept, REJECTED", "accept, EXPIRED", "accept, WITHDRAWN", "reject, ACCEPTED",
			"reject, REJECTED", "reject, EXPIRED", "reject, WITHDRAWN" })
	void aClosedOfferCannotBeAnswered(String answer, String status) {
		this.jdbc.update("update offers set status = ?", status);

		assertRefused(answer(answer, this.offer, this.farmer, "FARMER", 1), "OFFER_CLOSED");
		assertThat(status(this.offer)).isEqualTo(status);
		assertThat(available()).isEqualByComparingTo("60");
		assertThat(orders()).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = { "accept", "reject" })
	void anOfferWhoseTimeIsOverCannotBeAnswered(String answer) {
		this.jdbc.update("update offers set expires_at = now() - interval '1 second'");

		assertRefused(answer(answer, this.offer, this.farmer, "FARMER", 1), "OFFER_CLOSED");
		assertNothingChanged();
	}

	@ParameterizedTest
	@ValueSource(strings = { "accept", "reject" })
	void theFarmerAnswersOnlyTheTermsOnTheScreen(String answer) {
		// The buyer lowers the price while the farmer looks at the first version
		this.jdbc.update("update offers set price_per_unit = 1, total_value = 40, revision_no = 2");

		assertRefused(answer(answer, this.offer, this.farmer, "FARMER", 1), "OFFER_CHANGED");
		assertNothingChanged();
		assertThat(answer(answer, this.offer, this.farmer, "FARMER", 2)).hasStatusOk();
	}

	@ParameterizedTest
	@ValueSource(strings = { "accept", "reject" })
	void theAnswerSaysWhichVersionItIsFor(String answer) {
		MvcTestResult result = send(HttpMethod.POST, "/offers/" + this.offer + "/" + answer, this.farmer, "FARMER",
				"{}");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("revisionNo");
		assertNothingChanged();
	}

	@Test
	void nothingIsSavedWhenTheOrderFails() {
		// The database refuses a second order for one offer
		this.jdbc.update("""
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr)
				values (?, ?, ?, ?, 1, 5, 1, 1)
				""", this.offer, this.listing, this.farmer, this.buyer);

		assertThat(accept(this.offer)).hasStatus5xxServerError();

		assertThat(status(this.offer)).isEqualTo("PENDING");
		assertThat(available()).isEqualByComparingTo("60");
	}

	@RepeatedTest(5)
	void onlyOneOfTwoAcceptsAtTheSameMomentWins() {
		// 40 kg and 30 kg do not fit in 60 kg together
		long second = offerOf(this.farms.farmer(), "30");

		List<Integer> answers = atTheSameMoment(() -> accept(this.offer), () -> accept(second));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		assertThat(orders()).isOne();
		boolean firstWon = answers.getFirst() == 200;
		assertThat(available()).isEqualByComparingTo(firstWon ? "20" : "30");
		assertThat(status(this.offer)).isEqualTo(firstWon ? "ACCEPTED" : "PENDING");
		assertThat(status(second)).isEqualTo(firstWon ? "PENDING" : "ACCEPTED");
	}

	@RepeatedTest(5)
	void twoAcceptsThatFitAreBothSaved() {
		long second = offerOf(this.farms.farmer(), "20");

		assertThat(atTheSameMoment(() -> accept(this.offer), () -> accept(second))).containsExactly(200, 200);
		assertThat(orders()).isEqualTo(2);
		assertThat(available()).isEqualByComparingTo("0");
		assertThat(listingStatus()).isEqualTo("SOLD_OUT");
	}

	@RepeatedTest(5)
	void aDoubleClickMakesOneOrder() {
		// 20 kg fits in the listing twice, so only the offer can stop the second one
		this.jdbc.update("update offers set quantity = 20, total_value = 3010");

		assertThat(atTheSameMoment(() -> accept(this.offer), () -> accept(this.offer))).containsExactlyInAnyOrder(200,
				409);
		assertThat(orders()).isOne();
		assertThat(available()).isEqualByComparingTo("40");
	}

	@RepeatedTest(5)
	void anOfferIsAcceptedOrWithdrawnButNotBoth() {
		List<Integer> answers = atTheSameMoment(() -> accept(this.offer),
				() -> send(HttpMethod.POST, "/offers/" + this.offer + "/withdraw", this.buyer, "BUYER", null));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		assertSoldOnlyIfAccepted(answers.getFirst() == 200, "WITHDRAWN");
	}

	@RepeatedTest(5)
	void anOfferIsAcceptedOrRejectedButNotBoth() {
		List<Integer> answers = atTheSameMoment(() -> accept(this.offer), () -> reject(this.offer));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		assertSoldOnlyIfAccepted(answers.getFirst() == 200, "REJECTED");
	}

	@RepeatedTest(5)
	void aChangeAtTheSameMomentIsNeverAcceptedUnseen() {
		String change = """
				{ "pricePerUnit": 1, "quantity": 40, "lastDay": "%s", "revisionNo": 1 }
				""".formatted(LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(1));

		List<Integer> answers = atTheSameMoment(() -> accept(this.offer),
				() -> send(HttpMethod.PUT, "/offers/" + this.offer, this.buyer, "BUYER", change));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		assertSoldOnlyIfAccepted(answers.getFirst() == 200, "PENDING");
		if (answers.getFirst() == 200) {
			assertThat(this.jdbc.queryForObject("select unit_price_lkr from orders", BigDecimal.class))
				.isEqualByComparingTo("150.50");
		}
	}

	private void assertSoldOnlyIfAccepted(boolean accepted, String otherStatus) {
		assertThat(status(this.offer)).isEqualTo(accepted ? "ACCEPTED" : otherStatus);
		assertThat(orders()).isEqualTo(accepted ? 1 : 0);
		assertThat(available()).isEqualByComparingTo(accepted ? "20" : "60");
	}

	private void assertNothingChanged() {
		assertSoldOnlyIfAccepted(false, "PENDING");
		assertThat(this.events.stream(OfferAccepted.class)).isEmpty();
		assertThat(this.events.stream(OfferRejected.class)).isEmpty();
	}

	private static void assertRefused(MvcTestResult result, String code) {
		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
	}

	private static List<Integer> atTheSameMoment(Supplier<MvcTestResult> first, Supplier<MvcTestResult> second) {
		CompletableFuture<MvcTestResult> one = CompletableFuture.supplyAsync(first);
		CompletableFuture<MvcTestResult> two = CompletableFuture.supplyAsync(second);
		return List.of(one.join().getResponse().getStatus(), two.join().getResponse().getStatus());
	}

	/** An open offer of Rs 150.50 for one kilogram. */
	private long offerOf(long buyerId, String quantity) {
		BigDecimal price = new BigDecimal("150.50");
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, notes)
				values (?, ?, ?, ?, ?, timestamptz '2099-01-31 18:29:59Z', 'Test pickup') returning id
				""", Long.class, this.listing, buyerId, price, new BigDecimal(quantity),
				price.multiply(new BigDecimal(quantity)));
	}

	private String status(long offerId) {
		return this.jdbc.queryForObject("select status from offers where id = ?", String.class, offerId);
	}

	private String listingStatus() {
		return this.jdbc.queryForObject("select status from produce_listings", String.class);
	}

	private BigDecimal available() {
		return this.jdbc.queryForObject("select quantity_available from produce_listings", BigDecimal.class);
	}

	private int orders() {
		return this.jdbc.queryForObject("select count(*) from orders", Integer.class);
	}

	private MvcTestResult accept(long offerId) {
		return answer("accept", offerId, this.farmer, "FARMER", 1);
	}

	private MvcTestResult reject(long offerId) {
		return answer("reject", offerId, this.farmer, "FARMER", 1);
	}

	private MvcTestResult answer(String answer, long offerId, long userId, String role, int revisionNo) {
		return send(HttpMethod.POST, "/offers/" + offerId + "/" + answer, userId, role,
				"{ \"revisionNo\": " + revisionNo + " }");
	}

	private MvcTestResult send(HttpMethod method, String path, long userId, String role, String body) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		MockMvcTester.MockMvcRequestBuilder request = this.mvc.method(method)
			.uri("/api/marketplace" + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

}
