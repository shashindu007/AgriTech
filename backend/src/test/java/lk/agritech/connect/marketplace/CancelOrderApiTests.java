package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.finance.SaleIncomeTestData;
import lk.agritech.connect.marketplace.events.OrderCompleted;
import lk.agritech.connect.marketplace.events.OrderStatusChanged;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The farmer or the buyer cancels an order with a reason (ATC-074): real tokens, the
 * whole security filter chain and a real database. The order is 40 kg of a listing with
 * 200 kg, and 160 kg of it are left. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class CancelOrderApiTests {

	private static final String FARMER = "FARMER";

	private static final String BUYER = "BUYER";

	private static final String REASON = "The rain damaged the crop.";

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

	private long cycle;

	private long listing;

	private long order;

	@BeforeEach
	void createOrder() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		int beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		this.cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 200, 160, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, this.cycle, beans);
		this.order = this.jdbc.queryForObject("""
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr, collection_date, status)
				values (?, ?, ?, ?, 40, 5, 150.50, 6020, date '2099-01-20', 'READY_FOR_COLLECTION') returning id
				""", Long.class, offer(40, "ACCEPTED"), this.listing, this.farmer, this.buyer);
	}

	@AfterEach
	void deleteAll() {
		SaleIncomeTestData.deleteAll(this.jdbc);
		this.jdbc.update("delete from order_status_history");
		this.jdbc.update("delete from orders");
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	// Who may cancel

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.post().uri("/api/marketplace/orders/1/cancel").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DEALER", "OFFICER", "ADMIN" })
	void otherRolesCannotCancel(String role) {
		assertThat(cancel(role)).hasStatus(HttpStatus.FORBIDDEN);
		assertNothingChanged();
	}

	@Test
	void nobodyElseCanCancelTheOrder() {
		long other = this.farms.farmer();

		assertThat(post("orders/" + this.order + "/cancel", other, BUYER, body(REASON)))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertNothingChanged();
	}

	// Cancelling

	@ParameterizedTest
	@CsvSource({ "FARMER, OFFER_ACCEPTED", "BUYER, OFFER_ACCEPTED", "FARMER, AWAITING_CONFIRMATION",
			"BUYER, AWAITING_CONFIRMATION", "FARMER, READY_FOR_COLLECTION", "BUYER, READY_FOR_COLLECTION" })
	void eitherSideCancelsBeforeTheOrderIsCompleted(String side, String status) {
		this.jdbc.update("update orders set status = ?", status);
		assertThat(get(side)).bodyJson().extractingPath("$.order.canCancel").isEqualTo(true);

		MvcTestResult result = cancel(side);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("status", "CANCELLED")
			.containsEntry("canCancel", false)
			.containsEntry("canSuggestDate", false)
			.containsEntry("canConfirmDate", false)
			.containsEntry("canSuggestQuantity", false)
			.containsEntry("canComplete", false);
		assertThat(result).bodyJson()
			.extractingPath("$.history[0]")
			.asMap()
			.containsEntry("status", "CANCELLED")
			.containsEntry("changedBy", side)
			.containsEntry("note", REASON);
		assertThat(this.jdbc.queryForObject("select from_status from order_status_history", String.class))
			.isEqualTo(status);
	}

	@Test
	void theOtherSideIsToldOnce() {
		cancel(BUYER);

		assertThat(this.events.stream(OrderStatusChanged.class))
			.usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
			.containsExactly(new OrderStatusChanged(this.order, this.listing, this.farmer, this.buyer, this.buyer,
					"CANCELLED", null));
		assertThat(this.events.stream(OrderCompleted.class)).isEmpty();
	}

	@Test
	void theOtherSideSeesTheReason() {
		cancel(FARMER);

		assertThat(get(BUYER)).bodyJson().extractingPath("$.history[0].note").isEqualTo(REASON);
	}

	// The reason

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{ \"reason\": null }", "{ \"reason\": \"\" }", "{ \"reason\": \"  \\n \" }" })
	void aReasonIsRequired(String body) {
		assertThat(post("orders/" + this.order + "/cancel", this.farmer, FARMER, body))
			.hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("reason");
		assertNothingChanged();
	}

	@Test
	void theReasonHasAtMost500Characters() {
		assertThat(cancel(FARMER, "x".repeat(501))).hasStatus(HttpStatus.BAD_REQUEST);
		assertNothingChanged();
		assertThat(cancel(FARMER, "x".repeat(500))).hasStatusOk();
	}

	@Test
	void spacesAroundTheReasonAreNotSaved() {
		cancel(FARMER, "  " + REASON + "  ");

		assertThat(this.jdbc.queryForObject("select note from order_status_history", String.class)).isEqualTo(REASON);
	}

	// Too late

	@Test
	void aCompletedOrderCannotBeCancelled() {
		suggestQuantity("38");
		complete("38");

		assertThat(get(FARMER)).bodyJson().extractingPath("$.order.canCancel").isEqualTo(false);
		assertRefused(cancel(FARMER));
		assertRefused(cancel(BUYER));
		assertThat(status()).isEqualTo("COMPLETED");
		assertThat(available()).isEqualByComparingTo("160");
	}

	@Test
	void theQuantityComesBackOnlyOnce() {
		cancel(FARMER);

		assertRefused(cancel(BUYER));
		assertThat(available()).isEqualByComparingTo("200");
		assertThat(historySize()).isOne();
	}

	// The quantity

	@ParameterizedTest
	@ValueSource(strings = { "ACTIVE", "PAUSED" })
	void theQuantityGoesBackToAnOpenListing(String status) {
		this.jdbc.update("update produce_listings set status = ?", status);

		cancel(BUYER);

		assertListing(status, "200");
		// An edit form that was opened before this is refused
		assertThat(this.jdbc.queryForObject("select version from produce_listings", Integer.class)).isOne();
	}

	@Test
	void theWholeAgreedQuantityGoesBackAlsoWhenAFinalOneWaits() {
		suggestQuantity("30");

		assertThat(cancel(BUYER)).hasStatusOk();

		assertListing("ACTIVE", "200");
	}

	@Test
	void aSoldOutListingIsForSaleAgain() {
		soldOut();

		cancel(BUYER);

		assertListing("ACTIVE", "40");
	}

	@Test
	void aSoldOutHarvestIsForSaleAgainAlsoWhenItsDateIsOver() {
		fromHarvest();
		soldOut();

		cancel(BUYER);

		assertListing("ACTIVE", "40");
		assertThat(committed()).isEqualByComparingTo("200");
	}

	/** The farmer could not publish it either (ATC-056), so they decide first. */
	@ParameterizedTest
	@ValueSource(strings = { "update produce_listings set ready_date = date '2026-12-02'",
			"update crop_cycles set status = 'COMPLETED'" })
	void aSoldOutPlannedListingThatIsOverIsPaused(String over) {
		soldOut();
		this.jdbc.update(over);

		assertThat(cancel(BUYER)).hasStatusOk();

		assertListing("PAUSED", "40");
	}

	@ParameterizedTest
	@ValueSource(strings = { "CLOSED", "REMOVED" })
	void anEndedListingStaysEndedAndItsHarvestIsFree(String status) {
		fromHarvest();
		// Closing gave the 160 kg that were left back to the harvest
		this.jdbc.update("update produce_listings set status = ?", status);
		this.jdbc.update("update harvests set quantity_committed = 40");

		assertThat(cancel(BUYER)).hasStatusOk();

		// All of it is available, so the listing does not say that 40 kg were sold
		assertListing(status, "200");
		assertThat(committed()).isEqualByComparingTo("0");
	}

	@Test
	void aClosedPlannedListingHasNoHarvestToFree() {
		this.jdbc.update("update produce_listings set status = 'CLOSED'");

		assertThat(cancel(FARMER)).hasStatusOk();

		assertListing("CLOSED", "200");
	}

	@Test
	void anOpenListingKeepsItsPartOfTheHarvest() {
		fromHarvest();

		cancel(FARMER);

		assertListing("ACTIVE", "200");
		assertThat(committed()).isEqualByComparingTo("200");
	}

	// Two at the same moment

	@RepeatedTest(5)
	void whenBothCancelOnlyOneDoes() {
		assertThat(atTheSameMoment(() -> cancel(FARMER), () -> cancel(BUYER))).containsExactlyInAnyOrder(200, 409);
		assertThat(available()).isEqualByComparingTo("200");
		assertThat(historySize()).isOne();
	}

	@RepeatedTest(5)
	void anOrderIsNeverCompletedAndCancelled() {
		suggestQuantity("38");

		List<Integer> answers = atTheSameMoment(() -> complete("38"), () -> cancel(FARMER));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		boolean completed = answers.getFirst() == 200;
		assertThat(status()).isEqualTo(completed ? "COMPLETED" : "CANCELLED");
		assertThat(available()).isEqualByComparingTo(completed ? "160" : "200");
	}

	@RepeatedTest(5)
	void anotherSaleOfTheListingAtTheSameMomentIsCountedToo() {
		long offer = offer(50, "PENDING");

		assertThat(atTheSameMoment(() -> cancel(BUYER),
				() -> post("offers/" + offer + "/accept", this.farmer, FARMER, "{ \"revisionNo\": 1 }")))
			.containsExactly(200, 200);
		assertThat(available()).isEqualByComparingTo("150");
	}

	private void assertNothingChanged() {
		assertThat(status()).isEqualTo("READY_FOR_COLLECTION");
		assertThat(available()).isEqualByComparingTo("160");
		assertThat(historySize()).isZero();
	}

	private void assertListing(String status, String available) {
		Map<String, Object> row = this.jdbc.queryForMap("select status, quantity_available from produce_listings");
		assertThat(row).containsEntry("status", status);
		assertThat((BigDecimal) row.get("quantity_available")).isEqualByComparingTo(available);
	}

	private static void assertRefused(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("ORDER_CHANGED");
	}

	private static List<Integer> atTheSameMoment(Supplier<MvcTestResult> first, Supplier<MvcTestResult> second) {
		CompletableFuture<MvcTestResult> one = CompletableFuture.supplyAsync(first);
		CompletableFuture<MvcTestResult> two = CompletableFuture.supplyAsync(second);
		return List.of(one.join().getResponse().getStatus(), two.join().getResponse().getStatus());
	}

	private long offer(int quantity, String status) {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 150.50, ?, 150.50 * ?, timestamptz '2099-01-31 18:29:59Z', ?) returning id
				""", Long.class, this.listing, this.buyer, quantity, quantity, status);
	}

	private void soldOut() {
		this.jdbc.update("update produce_listings set status = 'SOLD_OUT', quantity_available = 0");
	}

	/** The listing is a recorded harvest of 200 kg, and all of it is in this listing. */
	private void fromHarvest() {
		long harvest = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_committed)
				values (?, date '2026-12-20', 200, 5, 200) returning id
				""", Long.class, this.cycle);
		this.jdbc.update("""
				update produce_listings set listing_kind = 'HARVESTED', harvest_id = ?, crop_cycle_id = null,
				                            ready_date = date '2026-12-20'
				""", harvest);
	}

	private String status() {
		return this.jdbc.queryForObject("select status from orders where id = ?", String.class, this.order);
	}

	private BigDecimal available() {
		return this.jdbc.queryForObject("select quantity_available from produce_listings", BigDecimal.class);
	}

	private BigDecimal committed() {
		return this.jdbc.queryForObject("select quantity_committed from harvests", BigDecimal.class);
	}

	private int historySize() {
		return this.jdbc.queryForObject("select count(*) from order_status_history", Integer.class);
	}

	private MvcTestResult cancel(String role) {
		return cancel(role, REASON);
	}

	private MvcTestResult cancel(String role, String reason) {
		return post("orders/" + this.order + "/cancel", userId(role), role, body(reason));
	}

	private void suggestQuantity(String quantity) {
		assertThat(this.mvc.put()
			.uri("/api/marketplace/orders/" + this.order + "/final-quantity")
			.header(HttpHeaders.AUTHORIZATION, token(this.farmer, FARMER))
			.contentType(MediaType.APPLICATION_JSON)
			.content("{ \"finalQuantity\": " + quantity + " }")
			.exchange()).hasStatusOk();
	}

	private MvcTestResult complete(String quantity) {
		return post("orders/" + this.order + "/complete", this.buyer, BUYER, "{ \"finalQuantity\": " + quantity + " }");
	}

	private long userId(String role) {
		return role.equals(BUYER) ? this.buyer : this.farmer;
	}

	private static String body(String reason) {
		return "{ \"reason\": \"" + reason + "\" }";
	}

	private MvcTestResult get(String role) {
		return this.mvc.get()
			.uri("/api/marketplace/orders/" + this.order)
			.header(HttpHeaders.AUTHORIZATION, token(userId(role), role))
			.exchange();
	}

	private MvcTestResult post(String path, long userId, String role, String body) {
		return this.mvc.post()
			.uri("/api/marketplace/" + path)
			.header(HttpHeaders.AUTHORIZATION, token(userId, role))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private String token(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

}
