package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.marketplace.events.OfferUpdated;
import lk.agritech.connect.marketplace.events.OfferWithdrawn;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * A buyer sees, changes and withdraws an open offer (ATC-064): real tokens, the whole
 * security filter chain and a real database. The listing has 60 kg, and the buyer offers
 * Rs 150 for 20 kg. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class ChangeOfferApiTests {

	/** Read again for every test, so a run over midnight does not fail. */
	private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Colombo"));

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PlatformTransactionManager transactions;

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
		assertThat(send(HttpMethod.POST, "/listings/" + this.listing + "/offers", this.buyer, "BUYER",
				body("150", "20", this.today)))
			.hasStatus(HttpStatus.CREATED);
		this.offer = this.jdbc.queryForObject("select id from offers", Long.class);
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
		assertThat(this.mvc.get().uri("/api/marketplace/listings/1/offers/mine").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.put().uri("/api/marketplace/offers/1").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri("/api/marketplace/offers/1/withdraw").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "DEALER", "OFFICER", "ADMIN" })
	void onlyBuyersSeeChangeAndWithdrawOffers(String role) {
		assertThat(mine(this.buyer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(change(this.buyer, role, body("160", "20", this.today))).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(withdraw(this.buyer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(status()).isEqualTo("PENDING");
	}

	@Test
	void aBuyerSeesTheOwnOpenOffer() {
		MvcTestResult result = mine(this.buyer, "BUYER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$[*].id").asArray().containsExactly((int) this.offer);
		assertThat(result).bodyJson().extractingPath("$[0].listingId").isEqualTo((int) this.listing);
		assertThat(result).bodyJson().extractingPath("$[0].pricePerUnit").isEqualTo(150.0);
		assertThat(result).bodyJson().extractingPath("$[0].quantity").isEqualTo(20.0);
		assertThat(result).bodyJson().extractingPath("$[0].unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$[0].totalValue").isEqualTo(3000.0);
		assertThat(result).bodyJson().extractingPath("$[0].expiresAt").isEqualTo(this.today + "T18:29:59Z");
		assertThat(result).bodyJson().extractingPath("$[0].status").isEqualTo("PENDING");
		assertThat(result).bodyJson().extractingPath("$[0].revisionNo").isEqualTo(1);
	}

	@Test
	void anotherBuyerDoesNotSeeTheOffer() {
		assertNoOpenOffer(mine(this.farms.farmer(), "BUYER"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "ACCEPTED", "REJECTED", "EXPIRED", "WITHDRAWN" })
	void aClosedOfferIsNotShownAsOpen(String status) {
		this.jdbc.update("update offers set status = ?", status);

		assertNoOpenOffer(mine(this.buyer, "BUYER"));
	}

	@Test
	void anOfferWhoseTimeIsOverIsNotShownAsOpen() {
		endTheTime();

		assertNoOpenOffer(mine(this.buyer, "BUYER"));
	}

	@Test
	void theBuyerChangesPriceQuantityLastDayAndNotes() {
		LocalDate lastDay = this.today.plusDays(5);

		MvcTestResult result = change(this.buyer, "BUYER", """
				{ "pricePerUnit": 160.50, "quantity": 30, "lastDay": "%s", "notes": " On Monday ", "revisionNo": 1 }
				""".formatted(lastDay));

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo((int) this.offer);
		assertThat(result).bodyJson().extractingPath("$.pricePerUnit").isEqualTo(160.5);
		assertThat(result).bodyJson().extractingPath("$.quantity").isEqualTo(30);
		assertThat(result).bodyJson().extractingPath("$.totalValue").isEqualTo(4815.0);
		assertThat(result).bodyJson().extractingPath("$.expiresAt").isEqualTo(lastDay + "T18:29:59Z");
		assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("On Monday");
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
		assertThat(result).bodyJson().extractingPath("$.revisionNo").isEqualTo(2);
		assertThat(this.jdbc.queryForMap("select * from offers"))
			.containsEntry("total_value", new BigDecimal("4815.00"))
			.containsEntry("notes", "On Monday")
			.containsEntry("revision_no", 2);
	}

	@Test
	void everyVersionIsKept() {
		assertThat(change(this.buyer, "BUYER", body("160", "20", this.today))).hasStatusOk();
		assertThat(change(this.buyer, "BUYER", body("170", "25", this.today, 2))).hasStatusOk();

		assertThat(this.jdbc.queryForList("""
				select revision_no || ': ' || price_per_unit || ' x ' || quantity from offer_revisions
				where changed_by = ? order by revision_no
				""", String.class, this.buyer)).containsExactly("1: 150.00 x 20.000", "2: 160.00 x 20.000",
				"3: 170.00 x 25.000");
	}

	@Test
	void theOtherModulesHearAboutEveryChange() {
		assertThat(change(this.buyer, "BUYER", body("160", "20", this.today))).hasStatusOk();

		assertThat(this.events.stream(OfferUpdated.class))
			.containsExactly(new OfferUpdated(this.offer, this.listing, this.farmer, this.buyer, 2));
	}

	@Test
	void anOldFormDoesNotOverwriteANewerChange() {
		// Two tabs are open. One lowers the quantity, then the other saves only a new
		// price
		assertThat(change(this.buyer, "BUYER", body("150", "10", this.today))).hasStatusOk();

		MvcTestResult old = change(this.buyer, "BUYER", body("160", "20", this.today));

		assertThat(old).hasStatus(HttpStatus.CONFLICT);
		assertThat(old).bodyJson().extractingPath("$.code").isEqualTo("OFFER_CHANGED");
		assertThat(this.jdbc.queryForObject("select quantity from offers", BigDecimal.class))
			.isEqualByComparingTo("10");
		assertThat(versions()).isEqualTo(2);
		assertThat(this.events.stream(OfferUpdated.class)).hasSize(1);
	}

	@Test
	void aChangeSaysWhichVersionItIsBasedOn() {
		MvcTestResult result = change(this.buyer, "BUYER", """
				{ "pricePerUnit": 160, "quantity": 20, "lastDay": "%s" }
				""".formatted(this.today));

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("revisionNo");
		assertThat(versions()).isOne();
	}

	@Test
	void savingWithoutAChangeMakesNoNewVersion() {
		assertThat(change(this.buyer, "BUYER", body("150.00", "20.0", this.today))).hasStatusOk();

		assertThat(versions()).isOne();
		assertThat(this.events.stream(OfferUpdated.class)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "0, 20, 0, 400", "160, 9.999, 0, 400", "160, 20, -1, 400", "160, 20, 31, 400", "160, 60.001, 0, 409" })
	void aChangeHasTheSameChecksAsANewOffer(String price, String quantity, int days, int status) {
		this.jdbc.update("update produce_listings set min_order_qty = 10");

		assertThat(change(this.buyer, "BUYER", body(price, quantity, this.today.plusDays(days)))).hasStatus(status);
		assertThat(versions()).isOne();
		assertThat(this.events.stream(OfferUpdated.class)).isEmpty();
	}

	@Test
	void noChangeWhenTheListingIsNotForSale() {
		this.jdbc.update("update produce_listings set status = 'PAUSED'");

		assertThat(change(this.buyer, "BUYER", body("160", "20", this.today))).hasStatus(HttpStatus.NOT_FOUND)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Listing not found.");
	}

	@Test
	void theBuyerWithdrawsTheOffer() {
		MvcTestResult result = withdraw(this.buyer, "BUYER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.id").isEqualTo((int) this.offer);
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("WITHDRAWN");
		assertThat(status()).isEqualTo("WITHDRAWN");
		assertThat(this.events.stream(OfferWithdrawn.class))
			.containsExactly(new OfferWithdrawn(this.offer, this.listing, this.farmer, this.buyer));
	}

	@Test
	void withdrawingWorksAlsoWhenTheListingIsNotForSale() {
		this.jdbc.update("update produce_listings set status = 'PAUSED'");

		assertThat(withdraw(this.buyer, "BUYER")).hasStatusOk();
	}

	@Test
	void anotherBuyerCannotChangeOrWithdrawTheOffer() {
		long other = this.farms.farmer();

		assertThat(change(other, "BUYER", body("1", "20", this.today))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(withdraw(other, "BUYER")).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(status()).isEqualTo("PENDING");
		assertThat(versions()).isOne();
	}

	@ParameterizedTest
	@ValueSource(strings = { "ACCEPTED", "REJECTED", "EXPIRED", "WITHDRAWN" })
	void aClosedOfferStaysAsItIs(String status) {
		this.jdbc.update("update offers set status = ?", status);
		// As after a sale of everything: the answer is still about the offer
		this.jdbc.update("update produce_listings set status = 'SOLD_OUT', quantity_available = 0");
		Map<String, Object> before = this.jdbc.queryForMap("select * from offers");

		assertClosed(change(this.buyer, "BUYER", body("160", "20", this.today)));
		assertClosed(withdraw(this.buyer, "BUYER"));
		assertThat(this.jdbc.queryForMap("select * from offers")).isEqualTo(before);
		assertThat(versions()).isOne();
		assertThat(this.events.stream(OfferUpdated.class)).isEmpty();
		assertThat(this.events.stream(OfferWithdrawn.class)).isEmpty();
	}

	@Test
	void anOfferWhoseTimeIsOverStaysAsItIs() {
		endTheTime();

		assertClosed(change(this.buyer, "BUYER", body("160", "20", this.today)));
		assertClosed(withdraw(this.buyer, "BUYER"));
		assertThat(status()).isEqualTo("PENDING");
	}

	@RepeatedTest(5)
	void aChangeAndAWithdrawalAtTheSameMomentEndWithdrawn() {
		CompletableFuture<Integer> changed = CompletableFuture
			.supplyAsync(() -> change(this.buyer, "BUYER", body("160", "20", this.today)).getResponse().getStatus());
		CompletableFuture<Integer> withdrawn = CompletableFuture
			.supplyAsync(() -> withdraw(this.buyer, "BUYER").getResponse().getStatus());

		assertThat(withdrawn.join()).isEqualTo(200);
		assertThat(changed.join()).isIn(200, 409);
		assertThat(status()).isEqualTo("WITHDRAWN");
		assertThat(versions()).isEqualTo((changed.join() == 200) ? 2 : 1);
	}

	@Test
	void aChangeThatWaitedForASaleOfEverythingSaysThatTheOfferIsClosed() {
		MvcTestResult result = changeWhileTheListingIsLocked(body("160", "20", this.today), """
				update offers set status = 'ACCEPTED'
				""", """
				update produce_listings set status = 'SOLD_OUT', quantity_available = 0
				""");

		assertClosed(result);
		assertThat(versions()).isOne();
	}

	@Test
	void aChangeThatWaitedDoesNotSayThatOldValuesWereSaved() {
		// The form has the values from before: without a second look, nothing seems to be
		// different
		MvcTestResult result = changeWhileTheListingIsLocked(body("150", "20", this.today), """
				update offers set quantity = 10, total_value = 1500, revision_no = 2
				""");

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("OFFER_CHANGED");
		assertThat(this.jdbc.queryForObject("select quantity from offers", BigDecimal.class))
			.isEqualByComparingTo("10");
	}

	@RepeatedTest(5)
	void onlyOneOfTwoChangesAtTheSameMomentIsSaved() {
		CompletableFuture<Integer> first = CompletableFuture
			.supplyAsync(() -> change(this.buyer, "BUYER", body("160", "20", this.today)).getResponse().getStatus());
		CompletableFuture<Integer> second = CompletableFuture
			.supplyAsync(() -> change(this.buyer, "BUYER", body("170", "20", this.today)).getResponse().getStatus());

		assertThat(List.of(first.join(), second.join())).containsExactlyInAnyOrder(200, 409);
		assertThat(versions()).isEqualTo(2);
	}

	/**
	 * Sends a change while another transaction, such as a sale, has the listing. That one
	 * runs the updates and ends only when the change is waiting for it.
	 */
	private MvcTestResult changeWhileTheListingIsLocked(String body, String... updates) {
		CompletableFuture<MvcTestResult> changed = new TransactionTemplate(this.transactions).execute((transaction) -> {
			this.jdbc.queryForList("select id from produce_listings for update");
			CompletableFuture<MvcTestResult> waiting = CompletableFuture
				.supplyAsync(() -> change(this.buyer, "BUYER", body));
			await().atMost(Duration.ofSeconds(10)).until(this::somebodyWaitsForALock);
			for (String update : updates) {
				this.jdbc.update(update);
			}
			return waiting;
		});
		return changed.join();
	}

	private boolean somebodyWaitsForALock() {
		return this.jdbc.queryForObject("""
				select count(*) > 0 from pg_stat_activity
				where datname = current_database() and wait_event_type = 'Lock'
				""", Boolean.class);
	}

	private static void assertNoOpenOffer(MvcTestResult result) {
		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$").asArray().isEmpty();
	}

	private static void assertClosed(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("OFFER_CLOSED");
	}

	private void endTheTime() {
		this.jdbc.update("update offers set expires_at = now() - interval '1 minute'");
	}

	private String status() {
		return this.jdbc.queryForObject("select status from offers", String.class);
	}

	private int versions() {
		return this.jdbc.queryForObject("select count(*) from offer_revisions", Integer.class);
	}

	private MvcTestResult mine(long userId, String role) {
		return send(HttpMethod.GET, "/listings/" + this.listing + "/offers/mine", userId, role, null);
	}

	private MvcTestResult change(long userId, String role, String body) {
		return send(HttpMethod.PUT, "/offers/" + this.offer, userId, role, body);
	}

	private MvcTestResult withdraw(long userId, String role) {
		return send(HttpMethod.POST, "/offers/" + this.offer + "/withdraw", userId, role, null);
	}

	/** A change of the first version. A new offer ignores the version. */
	private static String body(String price, String quantity, LocalDate lastDay) {
		return body(price, quantity, lastDay, 1);
	}

	private static String body(String price, String quantity, LocalDate lastDay, int revisionNo) {
		return """
				{ "pricePerUnit": %s, "quantity": %s, "lastDay": "%s", "revisionNo": %d }
				""".formatted(price, quantity, lastDay, revisionNo);
	}

	private MvcTestResult send(HttpMethod method, String path, long userId, String role, String body) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		MockMvcTester.MockMvcRequestBuilder request = this.mvc.method(method)
			.uri("/api/marketplace" + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

}
