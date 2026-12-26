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
 * The farmer and the buyer follow an order and agree on the collection date (ATC-070):
 * real tokens, the whole security filter chain and a real database. The order comes from
 * accepting an offer of Rs 150.50 for 40 kg. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class OrderStatusApiTests {

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	private static final LocalDate DATE = TODAY.plusDays(5);

	private static final LocalDate OTHER_DATE = TODAY.plusDays(9);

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
		long cycleId = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plotId, beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 200, 200, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, cycleId, beans);
		this.order = orderOf(this.buyer);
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

	// Who may do what

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.get().uri("/api/marketplace/orders").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.get().uri("/api/marketplace/orders/1").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.put().uri("/api/marketplace/orders/1/collection-date").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(this.mvc.post().uri("/api/marketplace/orders/1/confirm-date").exchange())
			.hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DEALER", "OFFICER", "ADMIN" })
	void onlyFarmersAndBuyersHaveOrders(String role) {
		assertThat(get("/orders", this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(get("/orders/" + this.order, this.farmer, role)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(suggest(this.farmer, role, DATE)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(confirm(this.buyer, role, DATE)).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void nobodyElseCanSeeOrChangeTheOrder() {
		long other = this.farms.farmer();

		assertNotFound(get("/orders/" + this.order, other, "FARMER"));
		assertNotFound(get("/orders/" + this.order, other, "BUYER"));
		assertNotFound(suggest(other, "FARMER", DATE));
		assertNotFound(confirm(other, "BUYER", DATE));
		assertThat(get("/orders", other, "FARMER")).bodyJson().extractingPath("$.items").asArray().isEmpty();
		assertThat(status()).isEqualTo("OFFER_ACCEPTED");
	}

	// Reading

	@ParameterizedTest
	@CsvSource({ "FARMER, true, false", "BUYER, false, false" })
	void bothSidesSeeTheAgreedTerms(String side, boolean canSuggest, boolean canConfirm) {
		MvcTestResult result = get("/orders/" + this.order, side.equals("FARMER") ? this.farmer : this.buyer, side);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson()
			.extractingPath("$.order")
			.asMap()
			.containsEntry("id", (int) this.order)
			.containsEntry("listingId", (int) this.listing)
			.containsEntry("side", side)
			.containsEntry("quantity", 40.0)
			.containsEntry("unitPrice", 150.5)
			.containsEntry("totalAmount", 6020.0)
			.containsEntry("collectionTerms", "Test pickup")
			.containsEntry("collectionDate", null)
			.containsEntry("status", "OFFER_ACCEPTED")
			.containsEntry("completedAt", null)
			.containsEntry("canSuggestDate", canSuggest)
			.containsEntry("canConfirmDate", canConfirm);
		assertThat(result).bodyJson().extractingPath("$.order.crop.nameEn").isEqualTo("Test Beans");
		assertThat(result).bodyJson().extractingPath("$.order.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.order.district.nameEn").asString().isNotBlank();
	}

	@Test
	void theAnswerNeverSaysWhoTheOtherSideIs() {
		MvcTestResult result = get("/orders/" + this.order, this.farmer, "FARMER");

		assertThat(result).hasStatusOk();
		assertThat(result).bodyText().doesNotContain("farmerId", "buyerId", "changedById", "phone", "email");
	}

	@Test
	void theHistorySaysWhichSideMadeEachStepAndWhen() {
		suggest(DATE);
		confirm(DATE);

		MvcTestResult result = get("/orders/" + this.order, this.buyer, "BUYER");

		assertThat(result).bodyJson()
			.extractingPath("$.history[*].status")
			.asArray()
			.containsExactly("OFFER_ACCEPTED", "AWAITING_CONFIRMATION", "READY_FOR_COLLECTION");
		assertThat(result).bodyJson()
			.extractingPath("$.history[*].changedBy")
			.asArray()
			.containsExactly("FARMER", "FARMER", "BUYER");
		assertThat(result).bodyJson()
			.extractingPath("$.history[*].changedAt")
			.asArray()
			.hasSize(3)
			.doesNotContainNull();
	}

	@Test
	void theListHasMyOrdersNewestFirstAndCountsEveryStatus() {
		long second = orderOf(this.farms.farmer());
		long third = orderOf(this.buyer);
		suggest(DATE);

		MvcTestResult mine = get("/orders?status=OFFER_ACCEPTED", this.farmer, "FARMER");
		assertThat(mine).bodyJson()
			.extractingPath("$.items[*].id")
			.asArray()
			.containsExactly((int) third, (int) second);
		assertThat(mine).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(mine).bodyJson()
			.extractingPath("$.counts[*].status")
			.asArray()
			.containsExactly("OFFER_ACCEPTED", "AWAITING_CONFIRMATION", "READY_FOR_COLLECTION", "COMPLETED",
					"CANCELLED");
		assertThat(mine).bodyJson().extractingPath("$.counts[*].count").asArray().containsExactly(2, 1, 0, 0, 0);

		assertThat(get("/orders?status=OFFER_ACCEPTED", this.buyer, "BUYER")).bodyJson()
			.extractingPath("$.items[*].id")
			.asArray()
			.containsExactly((int) third);
	}

	@Test
	void withoutAStatusTheListHasAllMyOrdersInPages() {
		long second = orderOf(this.buyer);
		suggest(DATE);

		MvcTestResult first = get("/orders?size=1", this.buyer, "BUYER");
		assertThat(first).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly((int) second);
		assertThat(first).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(first).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
		assertThat(get("/orders?size=1&page=1", this.buyer, "BUYER")).bodyJson()
			.extractingPath("$.items[*].id")
			.asArray()
			.containsExactly((int) this.order);
	}

	@ParameterizedTest
	@ValueSource(strings = { "page=-1", "size=0", "size=101", "status=SOLD" })
	void aBadPageOrStatusIs400(String query) {
		assertThat(get("/orders?" + query, this.buyer, "BUYER")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	// The steps

	@Test
	void theFarmerSuggestsADateAndTheBuyerIsAskedToConfirm() {
		MvcTestResult result = suggest(DATE);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.order.status").isEqualTo("AWAITING_CONFIRMATION");
		assertThat(result).bodyJson().extractingPath("$.order.collectionDate").isEqualTo(DATE.toString());
		assertThat(result).bodyJson().extractingPath("$.history").asArray().hasSize(2);
		assertThat(get("/orders/" + this.order, this.buyer, "BUYER")).bodyJson()
			.extractingPath("$.order.canConfirmDate")
			.isEqualTo(true);
		assertThat(lastStep()).containsEntry("from_status", "OFFER_ACCEPTED")
			.containsEntry("to_status", "AWAITING_CONFIRMATION")
			.containsEntry("changed_by", this.farmer);
		assertHeard(new OrderStatusChanged(this.order, this.listing, this.farmer, this.buyer, this.farmer,
				"AWAITING_CONFIRMATION", null));
	}

	@Test
	void theBuyerConfirmsTheDateAndTheProduceIsReadyForCollection() {
		suggest(DATE);
		this.events.clear();

		MvcTestResult result = confirm(DATE);

		assertThat(result).hasStatusOk();
		assertThat(result).bodyJson().extractingPath("$.order.status").isEqualTo("READY_FOR_COLLECTION");
		assertThat(result).bodyJson().extractingPath("$.order.collectionDate").isEqualTo(DATE.toString());
		assertThat(result).bodyJson().extractingPath("$.order.canConfirmDate").isEqualTo(false);
		assertThat(lastStep()).containsEntry("from_status", "AWAITING_CONFIRMATION")
			.containsEntry("to_status", "READY_FOR_COLLECTION")
			.containsEntry("changed_by", this.buyer);
		assertHeard(new OrderStatusChanged(this.order, this.listing, this.farmer, this.buyer, this.buyer,
				"READY_FOR_COLLECTION", null));
	}

	@Test
	void theFarmerCanChangeTheDateUntilTheBuyerConfirms() {
		suggest(DATE);
		this.events.clear();

		assertThat(suggest(OTHER_DATE)).hasStatusOk();

		assertThat(status()).isEqualTo("AWAITING_CONFIRMATION");
		assertThat(date()).isEqualTo(OTHER_DATE);
		assertThat(steps()).isEqualTo(3);
		assertThat(this.events.stream(OrderStatusChanged.class)).hasSize(1);
	}

	@Test
	void theSameDateAgainChangesNothing() {
		suggest(DATE);
		this.events.clear();

		assertThat(suggest(DATE)).hasStatusOk();

		assertThat(steps()).isEqualTo(2);
		assertThat(this.events.stream(OrderStatusChanged.class)).isEmpty();
	}

	@Test
	void theBuyerConfirmsOnlyTheDateOnTheScreen() {
		suggest(DATE);
		suggest(OTHER_DATE);

		assertRefused(confirm(DATE), "ORDER_CHANGED");
		assertThat(status()).isEqualTo("AWAITING_CONFIRMATION");
	}

	@Test
	void eachSideHasItsOwnStep() {
		assertThat(suggest(this.buyer, "BUYER", DATE)).hasStatus(HttpStatus.FORBIDDEN);
		suggest(DATE);
		assertThat(confirm(this.farmer, "FARMER", DATE)).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(status()).isEqualTo("AWAITING_CONFIRMATION");
	}

	@Test
	void nothingCanBeConfirmedBeforeThereIsADate() {
		assertRefused(confirm(DATE), "ORDER_CHANGED");
		assertThat(status()).isEqualTo("OFFER_ACCEPTED");
	}

	@ParameterizedTest
	@ValueSource(strings = { "READY_FOR_COLLECTION", "COMPLETED", "CANCELLED" })
	void noStepIsPossibleAfterThat(String status) {
		this.jdbc.update("""
				update orders set status = ?, collection_date = ?, final_quantity = quantity,
				                  final_quantity_by = farmer_id,
				                  completed_at = case when ? = 'COMPLETED' then now() end
				""", status, DATE, status);

		assertRefused(suggest(OTHER_DATE), "ORDER_CHANGED");
		assertRefused(confirm(DATE), "ORDER_CHANGED");
		assertThat(status()).isEqualTo(status);
		assertThat(date()).isEqualTo(DATE);
		assertThat(steps()).isOne();
	}

	@Test
	void theBuyerCannotConfirmADateThatIsOver() {
		suggest(DATE);
		this.jdbc.update("update orders set collection_date = ?", TODAY.minusDays(1));

		assertRefused(confirm(TODAY.minusDays(1)), "CONFLICT");
		assertThat(status()).isEqualTo("AWAITING_CONFIRMATION");
	}

	@ParameterizedTest
	@CsvSource({ "-1, 400", "0, 200", "365, 200", "366, 400" })
	void theDateIsFromTodayToAYearFromNow(int days, int expected) {
		MvcTestResult result = suggest(TODAY.plusDays(days));

		assertThat(result).hasStatus(expected);
		if (expected == 400) {
			assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("collectionDate");
			assertThat(status()).isEqualTo("OFFER_ACCEPTED");
		}
	}

	@Test
	void theDateIsRequired() {
		for (MvcTestResult result : List.of(
				send(HttpMethod.PUT, "/orders/" + this.order + "/collection-date", this.farmer, "FARMER", "{}"),
				send(HttpMethod.POST, "/orders/" + this.order + "/confirm-date", this.buyer, "BUYER", "{}"))) {
			assertThat(result).hasStatus(HttpStatus.BAD_REQUEST)
				.bodyJson()
				.extractingPath("$.errors[0].field")
				.isEqualTo("collectionDate");
		}
	}

	// Two at the same moment

	@RepeatedTest(5)
	void aDoubleClickConfirmsOnce() {
		suggest(DATE);

		assertThat(atTheSameMoment(() -> confirm(DATE), () -> confirm(DATE))).containsExactlyInAnyOrder(200, 409);
		assertThat(steps()).isEqualTo(3);
	}

	@RepeatedTest(5)
	void aNewDateAtTheSameMomentIsNeverConfirmedUnseen() {
		suggest(DATE);

		List<Integer> answers = atTheSameMoment(() -> confirm(DATE), () -> suggest(OTHER_DATE));

		assertThat(answers).containsExactlyInAnyOrder(200, 409);
		boolean confirmed = answers.getFirst() == 200;
		assertThat(status()).isEqualTo(confirmed ? "READY_FOR_COLLECTION" : "AWAITING_CONFIRMATION");
		assertThat(date()).isEqualTo(confirmed ? DATE : OTHER_DATE);
	}

	private void assertHeard(OrderStatusChanged event) {
		assertThat(this.events.stream(OrderStatusChanged.class))
			.usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
			.containsExactly(event);
	}

	private static void assertNotFound(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.NOT_FOUND)
			.bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Order not found.");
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

	/** An offer of Rs 150.50 for 40 kg that the farmer accepts. */
	private long orderOf(long buyerId) {
		long offer = this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, notes)
				values (?, ?, ?, 40, 6020, timestamptz '2099-01-31 18:29:59Z', 'Test pickup') returning id
				""", Long.class, this.listing, buyerId, new BigDecimal("150.50"));
		assertThat(
				send(HttpMethod.POST, "/offers/" + offer + "/accept", this.farmer, "FARMER", "{ \"revisionNo\": 1 }"))
			.hasStatusOk();
		return this.jdbc.queryForObject("select id from orders where offer_id = ?", Long.class, offer);
	}

	private String status() {
		return this.jdbc.queryForObject("select status from orders where id = ?", String.class, this.order);
	}

	private LocalDate date() {
		return this.jdbc.queryForObject("select collection_date from orders where id = ?", LocalDate.class, this.order);
	}

	private int steps() {
		return this.jdbc.queryForObject("select count(*) from order_status_history where order_id = ?", Integer.class,
				this.order);
	}

	private Map<String, Object> lastStep() {
		return this.jdbc.queryForMap("select * from order_status_history where order_id = ? order by id desc limit 1",
				this.order);
	}

	private MvcTestResult suggest(LocalDate date) {
		return suggest(this.farmer, "FARMER", date);
	}

	private MvcTestResult suggest(long userId, String role, LocalDate date) {
		return send(HttpMethod.PUT, "/orders/" + this.order + "/collection-date", userId, role, body(date));
	}

	private MvcTestResult confirm(LocalDate date) {
		return confirm(this.buyer, "BUYER", date);
	}

	private MvcTestResult confirm(long userId, String role, LocalDate date) {
		return send(HttpMethod.POST, "/orders/" + this.order + "/confirm-date", userId, role, body(date));
	}

	private static String body(LocalDate date) {
		return "{ \"collectionDate\": \"" + date + "\" }";
	}

	private MvcTestResult get(String path, long userId, String role) {
		return send(HttpMethod.GET, path, userId, role, null);
	}

	private MvcTestResult send(HttpMethod method, String path, long userId, String role, String body) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		MockMvcTester.MockMvcRequestBuilder request = this.mvc.method(method)
			.uri("/api/marketplace" + path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

}
