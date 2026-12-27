package lk.agritech.connect.finance;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.marketplace.events.OrderCompleted;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.modulith.events.core.DefaultFailedEventPublications;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * A completed sale is added to the farmer's income (ATC-072). The order is 40 kg for Rs
 * 150.50 each, ready for collection. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class SaleIncomeTests {

	private static final Instant NOON = Instant.parse("2026-12-20T06:30:00Z");

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ApplicationEventPublisher events;

	@Autowired
	private DefaultFailedEventPublications savedEvents;

	@Autowired
	private PlatformTransactionManager transactionManager;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long plot;

	private int beans;

	private long cycle;

	private long listing;

	private long order;

	@BeforeEach
	void createOrder() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		this.plot = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		this.cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, this.plot, this.beans);
		this.listing = this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 200, 160, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, this.farmer, this.cycle, this.beans);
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

	@Test
	void aCompletedOrderIsInTheIncomeAndTheSummaryWithTheFinalAmount() {
		String quantity = "{ \"finalQuantity\": 38.5 }";
		assertThat(onOrder(HttpMethod.PUT, "final-quantity", this.farmer, "FARMER", quantity)).hasStatusOk();
		assertThat(onOrder(HttpMethod.POST, "complete", this.buyer, "BUYER", quantity)).hasStatusOk();
		SaleIncomeTestData.waitForSales(this.jdbc);

		MvcTestResult list = get("/api/finance/income", this.farmer);
		assertThat(list).bodyJson().extractingPath("$.length()").isEqualTo(1);
		assertThat(list).bodyJson()
			.extractingPath("$[0]")
			.asMap()
			.containsEntry("source", "SALE")
			.containsEntry("amountLkr", 5794.25)
			.containsEntry("cropCycleId", (int) this.cycle)
			.containsEntry("orderId", (int) this.order)
			.containsEntry("plotName", "Test Field");
		assertThat(get("/api/finance/cycles/" + this.cycle + "/summary", this.farmer)).bodyJson()
			.extractingPath("$.incomeTotalLkr")
			.isEqualTo(5794.25);
		assertThat(get("/api/finance/income", this.buyer)).bodyJson().extractingPath("$").asArray().isEmpty();
	}

	@Test
	void aCancelledOrderIsNoIncome() {
		assertThat(onOrder(HttpMethod.POST, "cancel", this.farmer, "FARMER", "{ \"reason\": \"Test rain\" }"))
			.hasStatusOk();
		SaleIncomeTestData.waitForSales(this.jdbc);

		assertThat(income()).isEmpty();
	}

	@Test
	void aSoldHarvestCountsForItsCropAlsoWhenThatIsFinishedAndThePlotIsRemoved() {
		long harvest = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_committed)
				values (?, date '2026-12-20', 200, 5, 200) returning id
				""", Long.class, this.cycle);
		this.jdbc.update("update crop_cycles set current_stage = 'COMPLETED', status = 'COMPLETED'");
		this.jdbc.update("update plots set archived_at = now()");

		publish(sale(harvest, null, NOON));
		SaleIncomeTestData.waitForSales(this.jdbc);

		assertThat(income()).singleElement().satisfies((row) -> {
			assertThat(row).containsEntry("crop_cycle_id", this.cycle);
			assertThat(row).containsEntry("farmer_id", this.farmer);
		});
	}

	@Test
	void theSameSaleAgainIsNotAddedTwice() {
		publish(sale(null, this.cycle, NOON));
		SaleIncomeTestData.waitForSales(this.jdbc);
		publish(sale(null, this.cycle, NOON.plusSeconds(60)));
		SaleIncomeTestData.waitForSales(this.jdbc);

		assertThat(income()).hasSize(1);
	}

	/** Midnight in Sri Lanka is 18:30 UTC. */
	@ParameterizedTest
	@CsvSource({ "2026-12-20T18:29:59Z, 2026-12-20", "2026-12-20T18:30:00Z, 2026-12-21" })
	void theIncomeHasTheDayInSriLanka(Instant completedAt, String day) {
		publish(sale(null, this.cycle, completedAt));
		SaleIncomeTestData.waitForSales(this.jdbc);

		assertThat(income()).singleElement().satisfies((row) -> assertThat(row.get("income_date")).hasToString(day));
	}

	@Test
	void aSaleThatCouldNotBeSavedIsAddedWhenTheServerStartsAgain() {
		long missing = this.cycle + 1_000_000;
		publish(sale(null, missing, NOON));
		await().atMost(Duration.ofSeconds(10)).until(() -> this.jdbc.queryForObject("""
				select count(*) from event_publication
				where listener_id like '%SaleIncomeListener%' and status = 'FAILED'
				""", Integer.class) == 1);
		assertThat(income()).isEmpty();
		this.jdbc.update("""
				insert into crop_cycles (id, plot_id, crop_id, planting_date, expected_harvest_date)
				overriding system value values (?, ?, ?, date '2026-12-01', date '2027-03-01')
				""", missing, this.plot, this.beans);

		// What Spring calls at every start
		this.savedEvents.afterSingletonsInstantiated();
		SaleIncomeTestData.waitForSales(this.jdbc);

		assertThat(income()).singleElement()
			.satisfies((row) -> assertThat(row).containsEntry("crop_cycle_id", missing));
	}

	private OrderCompleted sale(Long harvestId, Long cycleId, Instant completedAt) {
		return new OrderCompleted(this.order, this.listing, this.farmer, this.buyer, this.buyer, harvestId, cycleId,
				new BigDecimal("6020.00"), completedAt);
	}

	private void publish(OrderCompleted event) {
		new TransactionTemplate(this.transactionManager)
			.executeWithoutResult((status) -> this.events.publishEvent(event));
	}

	private List<Map<String, Object>> income() {
		return this.jdbc.queryForList("select * from farm_income");
	}

	private MvcTestResult onOrder(HttpMethod method, String step, long userId, String role, String body) {
		return this.mvc.method(method)
			.uri("/api/marketplace/orders/" + this.order + "/" + step)
			.header(HttpHeaders.AUTHORIZATION, token(userId, role))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private MvcTestResult get(String uri, long userId) {
		return this.mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, token(userId, "FARMER")).exchange();
	}

	private String token(long userId, String role) {
		return "Bearer " + this.issuer.issue(userId, Set.of(role)).value();
	}

}
