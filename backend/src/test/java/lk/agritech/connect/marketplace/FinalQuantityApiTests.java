package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.List;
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
import org.springframework.dao.DataIntegrityViolationException;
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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * The farmer and the buyer agree on the final quantity, and the order is completed
 * (ATC-071): real tokens, the whole security filter chain and a real database. The order
 * is 40 kg for Rs 150.50 each, ready for collection. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class FinalQuantityApiTests {

	private static final String FARMER = "FARMER";

	private static final String BUYER = "BUYER";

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
		long offer = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 150.50, 40, 6020, timestamptz '2099-01-31 18:29:59Z', 'ACCEPTED') returning id
				""", Long.class, this.listing, this.buyer);
		this.order = this.jdbc.queryForObject("""
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr, collection_date, status)
				values (?, ?, ?, ?, 40, 5, 150.50, 6020, date '2099-01-20', 'READY_FOR_COLLECTION') returning id
				""", Long.class, offer, this.listing, this.farmer, this.buyer);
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

	// Who may do what

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.put().uri("/api/marketplace/orders/1/final-quantity").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri("/api/marketplace/orders/1/complete").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DEALER", "OFFICER", "ADMIN" })
	void otherRolesCannotCompleteAnOrder(String role) {
		assertThat(suggest(role, "38")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(complete(role, "38")).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void nobodyElseCanTouchTheOrder() {
		long other = this.farms.farmer();
		suggest(FARMER, "38");

		assertThat(send(HttpMethod.PUT, "final-quantity", other, BUYER, body("30"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.POST, "complete", other, BUYER, body("38"))).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(finalQuantity()).isEqualByComparingTo("38");
		assertThat(status()).isEqualTo("READY_FOR_COLLECTION");
	}

	// Suggesting

	@ParameterizedTest
	@CsvSource({ "FARMER, BUYER", "BUYER, FARMER" })
	void eitherSideSuggestsAndTheOtherSideIsAskedToConfirm(String side, String otherSide) {
		MvcTestResult mine = suggest(side, "38.5");

		assertThat(mine).hasStatusOk();
		assertThat(mine).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("status", "READY_FOR_COLLECTION")
			.containsEntry("quantity", 40.0)
			.containsEntry("totalAmount", 6020.0)
			.containsEntry("finalQuantity", 38.5)
			.containsEntry("finalTotal", 5794.25)
			.containsEntry("finalQuantityBy", side)
			.containsEntry("canSuggestQuantity", true)
			.containsEntry("canComplete", false);
		assertThat(get(otherSide)).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("finalQuantityBy", side)
			.containsEntry("canSuggestQuantity", true)
			.containsEntry("canComplete", true);
		assertThat(this.events.stream(OrderCompleted.class)).isEmpty();
	}

	@Test
	void beforeThatThereIsNoFinalQuantity() {
		assertThat(get(FARMER)).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("finalQuantity", null)
			.containsEntry("finalTotal", null)
			.containsEntry("finalQuantityBy", null)
			.containsEntry("canSuggestQuantity", true)
			.containsEntry("canComplete", false);
	}

	@Test
	void theOtherSideCanAnswerWithAnotherQuantity() {
		suggest(FARMER, "38");

		assertThat(suggest(BUYER, "36")).hasStatusOk();

		assertThat(finalQuantity()).isEqualByComparingTo("36");
		assertThat(get(FARMER)).bodyJson().extractingPath("$.order.canComplete").isEqualTo(true);
		assertThat(get(BUYER)).bodyJson().extractingPath("$.order.canComplete").isEqualTo(false);
	}

	@Test
	void theSameQuantityFromTheOtherSideStillWaitsForTheirConfirmation() {
		suggest(FARMER, "38");

		assertThat(suggest(BUYER, "38.000")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.order.canComplete")
			.isEqualTo(true);
		assertThat(status()).isEqualTo("READY_FOR_COLLECTION");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "1.2345", "40.001", "9999999999" })
	void aBadQuantityIs400(String quantity) {
		assertThat(suggest(FARMER, quantity)).hasStatus(HttpStatus.BAD_REQUEST)
			.bodyJson()
			.extractingPath("$.errors[0].field")
			.isEqualTo("finalQuantity");
		assertThat(finalQuantity()).isNull();
	}

	@Test
	void theQuantityIsRequired() {
		for (MvcTestResult result : List.of(send(HttpMethod.PUT, "final-quantity", this.farmer, FARMER, "{}"),
				send(HttpMethod.POST, "complete", this.buyer, BUYER, "{}"))) {
			assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.errors[0].field")
				.isEqualTo("finalQuantity");
		}
	}

	@Test
	void piecesAreWholeNumbers() {
		this.jdbc.update("update orders set unit_id = (select min(id) from units where kind = 'COUNT')");

		assertThat(suggest(FARMER, "38.5")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(suggest(FARMER, "38")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.order.unitKind")
			.isEqualTo("COUNT");
	}

	@Test
	void theTotalIsAtLeastOneCent() {
		this.jdbc.update("update orders set unit_price_lkr = 0.01, total_amount_lkr = 0.40");

		assertThat(suggest(FARMER, "0.1")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// Completing

	@ParameterizedTest
	@CsvSource({ "FARMER, BUYER", "BUYER, FARMER" })
	void theOtherSideConfirmsAndTheOrderIsCompletedWithTheFinalTotal(String side, String otherSide) {
		suggest(side, "38.5");

		MvcTestResult result = complete(otherSide, "38.5");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("status", "COMPLETED")
			.containsEntry("quantity", 40.0)
			.containsEntry("finalQuantity", 38.5)
			.containsEntry("finalTotal", 5794.25)
			.containsEntry("totalAmount", 5794.25)
			.containsEntry("canSuggestQuantity", false)
			.containsEntry("canComplete", false);
		assertThat(result).bodyJson().extractingPath("$.order.completedAt").isNotNull();
		assertThat(result).bodyJson().extractingPath("$.history[0].status").isEqualTo("COMPLETED");
		assertThat(result).bodyJson().extractingPath("$.history[0].changedBy").isEqualTo(otherSide);
	}

	@Test
	void theFinalQuantityCanBeTheAgreedOne() {
		suggest(FARMER, "40");

		assertThat(complete(BUYER, "40")).hasStatusOk()
			.bodyJson()
			.extractingPath("$.order.totalAmount")
			.isEqualTo(6020.0);
	}

	@Test
	void theFarmRecordsHearOnceWhatWasSold() {
		suggest(FARMER, "38.5");
		complete(BUYER, "38.5");

		assertThat(this.events.stream(OrderCompleted.class)).singleElement().satisfies((event) -> {
			assertThat(event.orderId()).isEqualTo(this.order);
			assertThat(event.listingId()).isEqualTo(this.listing);
			assertThat(event.farmerId()).isEqualTo(this.farmer);
			assertThat(event.buyerId()).isEqualTo(this.buyer);
			assertThat(event.completedBy()).isEqualTo(this.buyer);
			assertThat(event.harvestId()).isNull();
			assertThat(event.cropCycleId()).isEqualTo(this.cycle);
			assertThat(event.totalAmount()).isEqualByComparingTo("5794.25");
			assertThat(this.jdbc.queryForObject("select completed_at from orders", Timestamp.class))
				.isEqualTo(Timestamp.from(event.completedAt()));
		});
		// The other side would get two messages about the same thing
		assertThat(this.events.stream(OrderStatusChanged.class)).isEmpty();
	}

	@Test
	void theFarmRecordsHearWhichHarvestWasSold() {
		long harvest = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_committed)
				values (?, date '2026-12-20', 200, 5, 200) returning id
				""", Long.class, this.cycle);
		this.jdbc.update("update produce_listings set listing_kind = 'HARVESTED', harvest_id = ?, crop_cycle_id = null",
				harvest);
		suggest(FARMER, "38");
		complete(BUYER, "38");

		assertThat(this.events.stream(OrderCompleted.class)).singleElement().satisfies((event) -> {
			assertThat(event.harvestId()).isEqualTo(harvest);
			assertThat(event.cropCycleId()).isNull();
		});
	}

	@Test
	void nobodyConfirmsTheirOwnQuantity() {
		suggest(BUYER, "10");

		assertThat(complete(BUYER, "10")).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(status()).isEqualTo("READY_FOR_COLLECTION");
	}

	@Test
	void onlyTheQuantityOnTheScreenIsConfirmed() {
		suggest(FARMER, "38");
		suggest(FARMER, "39");

		assertRefused(complete(BUYER, "38"));
		assertThat(status()).isEqualTo("READY_FOR_COLLECTION");
	}

	@Test
	void nothingCanBeConfirmedBeforeThereIsAQuantity() {
		assertRefused(complete(BUYER, "40"));
		assertThat(status()).isEqualTo("READY_FOR_COLLECTION");
	}

	@ParameterizedTest
	@ValueSource(strings = { "OFFER_ACCEPTED", "AWAITING_CONFIRMATION", "CANCELLED" })
	void onlyAnOrderThatIsReadyForCollectionCanBeCompleted(String status) {
		suggest(FARMER, "38");
		this.jdbc.update("update orders set status = ?", status);

		assertRefused(suggest(FARMER, "37"));
		assertRefused(complete(BUYER, "38"));
		assertThat(get(BUYER)).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("canSuggestQuantity", false)
			.containsEntry("canComplete", false);
		assertThat(status()).isEqualTo(status);
	}

	@Test
	void aCompletedOrderIsLocked() {
		suggest(FARMER, "38");
		complete(BUYER, "38");

		assertRefused(suggest(FARMER, "30"));
		assertRefused(suggest(BUYER, "30"));
		assertRefused(complete(BUYER, "38"));
		assertThat(finalQuantity()).isEqualByComparingTo("38");
	}

	@Test
	void theRestDoesNotGoBackToTheListing() {
		suggest(FARMER, "30");
		complete(BUYER, "30");

		assertThat(this.jdbc.queryForObject("select quantity_available from produce_listings", BigDecimal.class))
			.isEqualByComparingTo("160");
	}

	// The rules of the database

	@ParameterizedTest
	@ValueSource(strings = { "final_quantity = 41, final_quantity_by = farmer_id",
			"final_quantity = 0, final_quantity_by = farmer_id", "final_quantity = 38", "final_quantity_by = farmer_id",
			"status = 'COMPLETED', completed_at = now()",
			"status = 'COMPLETED', completed_at = now(), final_quantity = 38, final_quantity_by = farmer_id" })
	void theDatabaseRefusesAnOrderThatDoesNotAddUp(String change) {
		assertThatExceptionOfType(DataIntegrityViolationException.class)
			.isThrownBy(() -> this.jdbc.update("update orders set " + change));
	}

	// Two at the same moment

	@RepeatedTest(5)
	void aDoubleClickCompletesOnce() {
		suggest(FARMER, "38");

		assertThat(atTheSameMoment(() -> complete(BUYER, "38"), () -> complete(BUYER, "38")))
			.containsExactlyInAnyOrder(200, 409);
		assertThat(this.jdbc.queryForObject("select count(*) from order_status_history", Integer.class)).isOne();
	}

	@RepeatedTest(5)
	void anotherQuantityAtTheSameMomentIsNeverConfirmedUnseen() {
		suggest(FARMER, "38");

		List<Integer> answers = atTheSameMoment(() -> complete(BUYER, "38"), () -> suggest(FARMER, "39"));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		boolean completed = answers.getFirst() == 200;
		assertThat(status()).isEqualTo(completed ? "COMPLETED" : "READY_FOR_COLLECTION");
		assertThat(finalQuantity()).isEqualByComparingTo(completed ? "38" : "39");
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

	private String status() {
		return this.jdbc.queryForObject("select status from orders", String.class);
	}

	private BigDecimal finalQuantity() {
		return this.jdbc.queryForObject("select final_quantity from orders", BigDecimal.class);
	}

	private MvcTestResult suggest(String role, String quantity) {
		return send(HttpMethod.PUT, "final-quantity", userId(role), role, body(quantity));
	}

	private MvcTestResult complete(String role, String quantity) {
		return send(HttpMethod.POST, "complete", userId(role), role, body(quantity));
	}

	private long userId(String role) {
		return role.equals(BUYER) ? this.buyer : this.farmer;
	}

	private static String body(String quantity) {
		return "{ \"finalQuantity\": " + quantity + " }";
	}

	private MvcTestResult get(String role) {
		return this.mvc.get()
			.uri("/api/marketplace/orders/" + this.order)
			.header(HttpHeaders.AUTHORIZATION, token(userId(role), role))
			.exchange();
	}

	private MvcTestResult send(HttpMethod method, String step, long userId, String role, String body) {
		return this.mvc.method(method)
			.uri("/api/marketplace/orders/" + this.order + "/" + step)
			.header(HttpHeaders.AUTHORIZATION, token(userId, role))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private String token(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

}
