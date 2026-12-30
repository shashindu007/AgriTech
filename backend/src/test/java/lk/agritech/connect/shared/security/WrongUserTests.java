package lk.agritech.connect.shared.security;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.finance.SaleIncomeTestData;
import lk.agritech.connect.shared.security.ApiEndpoints.Endpoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nobody reaches the records of someone else (ATC-100, NFR-SEC-10). A farmer, a buyer, a
 * dealer and an officer have one of everything. A stranger with the same roles calls
 * every endpoint with their IDs: the answer is 404, the same as for an ID that does not
 * exist, and nothing in the database changes. The owner then makes the same call, which
 * proves that the call itself was right.
 * <p>
 * A new endpoint with an ID in its path needs a line in {@link #OWNED} or
 * {@link #NOBODYS}; until then a test fails. People, farms and crops are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class WrongUserTests {

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

	/** Things that belong to nobody: every user of the role may open them. */
	private static final Set<String> NOBODYS = Set.of("GET /api/crops/crops/{cropId}",
			"GET /api/crops/crops/{cropId}/varieties", "GET /api/crops/crops/{cropId}/quality-grades",
			"GET /api/guidance/articles/{id}",
			// The market is for everyone; my offers on a listing are only mine
			"GET /api/marketplace/listings/{id}", "POST /api/marketplace/listings/{id}/offers",
			"GET /api/marketplace/listings/{id}/offers/mine",
			// The shop of an approved dealer, as farmers see it (ATC-077)
			"GET /api/inputshop/dealers/{id}",
			// An approved product, as every farmer sees it (ATC-081)
			"GET /api/inputshop/products/{id}",
			// Open with the signature in the link (FileApiTests)
			"GET /api/shared/files/content/{key}");

	/** Everything a test can change, to see that nothing did. */
	private static final List<String> TABLES = List.of("farms", "plots", "plot_changes", "crop_cycles",
			"crop_stage_changes", "farm_activities", "input_usages", "expenses", "harvests", "record_photos",
			"farm_reminders", "farm_income", "guidance_articles", "produce_listings", "listing_photos", "offers",
			"offer_revisions", "orders", "order_status_history", "price_alerts", "notifications", "files",
			"weather_alerts", "input_products", "input_orders");

	private static final Map<String, Case> OWNED = new LinkedHashMap<>();

	static {
		farmer("GET /api/farms/farms/{id}", "farm", null);
		farmer("PUT /api/farms/farms/{id}", "farm", "{'name': 'Changed', 'districtId': 4}");
		farmer("GET /api/farms/plots/{id}", "plot", null);
		farmer("GET /api/farms/plots/{id}/changes", "plot", null);
		farmer("PUT /api/farms/plots/{id}", "plot", "{'name': 'Changed', 'areaValue': 1, 'areaUnitCode': 'ACRE'}");
		farmer("DELETE /api/farms/plots/{id}", "plot", null);

		farmer("GET /api/crops/crop-cycles/{id}", "cycle", null);
		farmer("PUT /api/crops/crop-cycles/{id}", "cycle",
				"{'plantingDate': '$planted', 'expectedHarvestDate': '$soon', 'notes': 'Changed'}");
		farmer("GET /api/crops/crop-cycles/{id}/stage-changes", "cycle", null);
		farmer("POST /api/crops/crop-cycles/{id}/stage", "cycle", "{'stage': 'FLOWERING'}");
		farmer("GET /api/crops/crop-cycles/{cycleId}/activities", "cycle", null);
		farmer("POST /api/crops/crop-cycles/{cycleId}/activities", "cycle",
				"{'activityType': 'WEEDING', 'activityDate': '$today'}");
		farmer("POST /api/crops/crop-cycles/{cycleId}/fertilizer-uses", "cycle",
				"{'productName': 'Urea', 'quantity': 1, 'unitId': 5, 'applicationDate': '$today', 'costLkr': 100}");
		farmer("GET /api/crops/crop-cycles/{cycleId}/expenses", "cycle", null);
		farmer("POST /api/crops/crop-cycles/{cycleId}/expenses", "cycle",
				"{'category': 'SEED', 'expenseDate': '$today', 'amountLkr': 100}");
		farmer("GET /api/crops/crop-cycles/{cycleId}/harvests", "cycle", null);
		farmer("POST /api/crops/crop-cycles/{cycleId}/harvests", "cycle",
				"{'harvestDate': '$today', 'quantity': 10, 'unitId': 5}");
		farmer("GET /api/crops/crop-cycles/{cycleId}/photos", "cycle", null);
		farmer("POST /api/crops/crop-cycles/{cycleId}/photos", "cycle", "{'fileId': $freeFile}");
		farmer("DELETE /api/crops/crop-cycles/{cycleId}/photos/{photoId}", "photo", null);
		farmer("PUT /api/crops/reminders/{id}", "reminder",
				"{'reminderType': 'OTHER', 'title': 'Changed', 'dueAt': '$soonT06:00:00Z'}");
		farmer("POST /api/crops/reminders/{id}/done", "reminder", null);
		farmer("POST /api/crops/reminders/{id}/skip", "reminder", null);
		farmer("POST /api/crops/reminders/{id}/reopen", "reminder", null);
		farmer("DELETE /api/crops/reminders/{id}", "reminder", null);
		farmer("GET /api/finance/cycles/{id}/summary", "cycle", null);

		farmer("PUT /api/marketplace/listings/{id}", "listing",
				"{'quantity': 150, 'readyDate': '$soon', 'version': 0}");
		farmer("POST /api/marketplace/listings/{id}/status", "listing", "{'status': 'PAUSED', 'version': 0}");
		farmer("GET /api/marketplace/listings/{id}/offers", "listing", null);
		farmer("POST /api/marketplace/offers/{id}/accept", "offer", "{'revisionNo': 1}");
		farmer("POST /api/marketplace/offers/{id}/reject", "offer", "{'revisionNo': 1}");
		buyer("PUT /api/marketplace/offers/{id}", "offer",
				"{'pricePerUnit': 10, 'quantity': 5, 'lastDay': '$soon', 'revisionNo': 1}");
		buyer("POST /api/marketplace/offers/{id}/withdraw", "offer", null);
		farmer("GET /api/marketplace/orders/{id}", "order", null);
		farmer("PUT /api/marketplace/orders/{id}/collection-date", "order", "{'collectionDate': '$soon'}");
		buyer("POST /api/marketplace/orders/{id}/confirm-date", "order", "{'collectionDate': '$soon'}");
		farmer("PUT /api/marketplace/orders/{id}/final-quantity", "order", "{'finalQuantity': 30}");
		buyer("POST /api/marketplace/orders/{id}/complete", "order", "{'finalQuantity': 40}");
		buyer("POST /api/marketplace/orders/{id}/cancel", "order", "{'reason': 'Not needed any more.'}");

		farmer("PUT /api/prices/alerts/{id}", "priceAlert", "{'direction': 'AT_OR_ABOVE', 'targetPriceLkr': 400}");
		farmer("POST /api/prices/alerts/{id}/reactivate", "priceAlert", null);
		farmer("DELETE /api/prices/alerts/{id}", "priceAlert", null);
		farmer("GET /api/weather/forecast/plots/{plotId}", "plot", null);

		dealer("PUT /api/inputshop/products/{id}", "product",
				"{'categoryId': 4, 'name': 'Changed', 'description': 'Test words.', 'packageSize': 1, 'packageUnitId': 9, "
						+ "'priceLkr': 10, 'stockQty': 5, 'stockStatus': 'IN_STOCK', 'version': 0}");
		dealer("PUT /api/inputshop/products/{id}/stock-and-price", "product",
				"{'priceLkr': 10, 'stockQty': 5, 'stockStatus': 'IN_STOCK', 'version': 0}");
		dealer("GET /api/inputshop/orders/received/{id}", "inputOrder", null);
		farmer("GET /api/inputshop/orders/mine/{id}", "inputOrder", null);
		dealer("POST /api/inputshop/orders/received/{id}/status", "inputOrder",
				"{'seenStatus': 'NEW', 'status': 'CONFIRMED'}");

		officer("GET /api/guidance/articles/mine/{id}", null);
		officer("PUT /api/guidance/articles/mine/{id}", "{'articleType': 'GUIDE', 'topic': 'IRRIGATION', "
				+ "'language': 'EN', 'title': 'Changed', 'body': 'Test step.', 'officerAdvised': false}");
		officer("POST /api/guidance/articles/mine/{id}/submit", null);

		farmer("GET /api/shared/files/{id}", "freeFile", null);
		farmer("DELETE /api/shared/files/{id}", "freeFile", null);
		farmer("POST /api/notifications/notifications/{id}/read", "notification", null);
	}

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	private RequestMappingHandlerMapping mappings;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long dealer;

	private long officer;

	private long stranger;

	private int beans;

	private final Map<String, Long> ids = new LinkedHashMap<>();

	private static void farmer(String endpoint, String id, String body) {
		OWNED.put(endpoint, new Case(endpoint, id, body, Owner.FARMER));
	}

	private static void buyer(String endpoint, String id, String body) {
		OWNED.put(endpoint, new Case(endpoint, id, body, Owner.BUYER));
	}

	private static void dealer(String endpoint, String id, String body) {
		OWNED.put(endpoint, new Case(endpoint, id, body, Owner.DEALER));
	}

	private static void officer(String endpoint, String body) {
		OWNED.put(endpoint, new Case(endpoint, "advice", body, Owner.OFFICER));
	}

	static Stream<Case> owned() {
		return OWNED.values().stream();
	}

	@BeforeEach
	void createOneOfEverything() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		this.dealer = this.farms.farmer();
		this.officer = this.farms.farmer();
		this.stranger = this.farms.farmer();
		this.beans = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE') returning id", Integer.class);
		long farm = add("farm", this.farms.farm(this.farmer, "Test Farm"));
		long plot = add("plot", this.farms.plot(farm, "Test Field"));
		long cycle = add("cycle", """
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date, current_stage)
				values (?, ?, ?, ?, 'GROWING') returning id
				""", plot, this.beans, TODAY.minusDays(20), TODAY.plusDays(60));
		add("harvest", """
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg)
				values (?, ?, 50, 5, 50) returning id
				""", cycle, TODAY.minusDays(1));
		add("photo", "insert into record_photos (crop_cycle_id, file_id) values (?, ?) returning id", cycle,
				file("used", "CROP_PHOTO"));
		add("freeFile", file("free", "CROP_PHOTO"));
		add("listingFile", file("listing", "LISTING_PHOTO"));
		add("reminder", """
				insert into farm_reminders (farmer_id, reminder_type, title, due_at)
				values (?, 'OTHER', 'Buy seeds', now() + interval '1 day') returning id
				""", this.farmer);
		add("notification", """
				insert into notifications (user_id, type, link, event_key)
				values (?, 'CROP_REMINDER', '/farm/reminders', 'test:1') returning id
				""", this.farmer);
		int rule = this.jdbc.queryForObject("select min(id) from weather_alert_rules", Integer.class);
		add("alert", """
				insert into weather_alerts (plot_id, crop_cycle_id, rule_id, forecast_date, forecast_value,
				                            forecast_fetched_at)
				values (?, ?, ?, ?, 80, now()) returning id
				""", plot, cycle, rule, TODAY.plusDays(1));
		// Reached, so it can be switched on again
		add("priceAlert", """
				insert into price_alerts (user_id, crop_id, price_type, unit_id, direction, target_price_lkr, is_active)
				values (?, ?, 'WHOLESALE', 5, 'AT_OR_ABOVE', 350, false) returning id
				""", this.farmer, this.beans);
		add("advice", """
				insert into guidance_articles (article_type, topic, translation_group_id, language, title, body,
				                               source_name, author_id)
				values ('GUIDE', 'IRRIGATION', gen_random_uuid(), 'EN', 'Test advice', 'Test step.', 'Test source', ?)
				returning id
				""", this.officer);
		sell(cycle);
		sellSupplies();
	}

	@AfterEach
	void deleteAll() {
		SaleIncomeTestData.deleteAll(this.jdbc);
		for (String table : List.of("input_order_items", "input_orders", "input_products", "verification_requests",
				"price_alerts", "guidance_articles", "weather_alerts", "notifications", "farm_reminders",
				"order_status_history", "orders", "offer_revisions", "offers", "listing_photos", "produce_listings",
				"record_photos", "files", "input_usages", "expenses", "farm_activities", "harvests",
				"crop_stage_changes", "crop_cycles", "crops")) {
			this.jdbc.update("delete from " + table);
		}
		this.farms.deleteAll();
		this.ids.clear();
	}

	@Test
	void everyEndpointWithAnIdIsInOneOfTheTables() {
		Set<String> missing = new TreeSet<>();
		for (Endpoint endpoint : ApiEndpoints.of(this.mappings)) {
			// Administrators work with everyone's records; EndpointPermissionTests checks
			// the role
			boolean forAdmins = endpoint.path().startsWith("/api/admin/");
			if (endpoint.hasId() && !forAdmins && !OWNED.containsKey(endpoint.name())
					&& !NOBODYS.contains(endpoint.name())) {
				missing.add(endpoint.name());
			}
		}

		assertThat(missing).as("Whose record is it? Add a line to OWNED or NOBODYS").isEmpty();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("owned")
	void aStrangerGetsNotFoundAndChangesNothing(Case test) {
		Map<String, String> before = everything();

		assertThat(call(test, this.stranger)).hasStatus(HttpStatus.NOT_FOUND);

		assertThat(everything()).isEqualTo(before);
		// The owner is let in: the 404 was about the person, not about a mistake in the
		// call
		assertThat(call(test, ownerOf(test)))
			.satisfies((result) -> assertThat(result.getResponse().getStatus()).isNotIn(400, 401, 403, 404, 405, 500));
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("idsInsideARequest")
	void anIdInsideARequestIsCheckedToo(String method, String path, String body) {
		Map<String, String> before = everything();

		MvcTestResult result = send(method, path, body, this.stranger);

		assertThat(result.getResponse().getStatus()).isIn(400, 404);
		assertThat(everything()).isEqualTo(before);
	}

	static Stream<Arguments> idsInsideARequest() {
		return Stream.of(
				Arguments.of("POST", "/api/farms/plots",
						"{'farmId': $farm, 'name': 'Mine now', 'areaValue': 1, 'areaUnitCode': 'ACRE'}"),
				Arguments.of("POST", "/api/crops/crop-cycles",
						"{'plotId': $plot, 'cropId': $beans, 'plantingDate': '$today', 'expectedHarvestDate': '$soon'}"),
				Arguments.of("POST", "/api/crops/reminders",
						"{'reminderType': 'WATERING', 'cropCycleId': $cycle, 'dueAt': '$soonT06:00:00Z'}"),
				Arguments.of("POST", "/api/crops/reminders",
						"{'reminderType': 'WATERING', 'plotId': $plot, 'dueAt': '$soonT06:00:00Z'}"),
				Arguments.of("POST", "/api/finance/income",
						"{'source': 'SALE', 'incomeDate': '$today', 'amountLkr': 5, 'cropCycleId': $cycle}"),
				Arguments.of("POST", "/api/marketplace/listings",
						"{'listingKind': 'HARVESTED', 'harvestId': $harvest, 'quantity': 1}"),
				Arguments.of("POST", "/api/marketplace/listings",
						"{'listingKind': 'PLANNED', 'cropCycleId': $cycle, 'quantity': 1, 'unitId': 5, "
								+ "'readyDate': '$soon'}"),
				Arguments.of("GET", "/api/farms/plots?farmId=$farm", null),
				Arguments.of("GET", "/api/crops/timeline?from=$today&to=$soon&cropCycleId=$cycle", null));
	}

	@Test
	void aStrangerCannotDismissMyWeatherAlert() {
		Map<String, String> before = everything();

		send("POST", "/api/weather/alerts/dismiss", "{'alertIds': [$alert]}", this.stranger);

		assertThat(everything()).isEqualTo(before);
	}

	@Test
	void listsShowNothingOfSomeoneElse() {
		for (String path : List.of("/api/farms/farms", "/api/farms/plots", "/api/crops/crop-cycles",
				"/api/crops/crop-cycles/history", "/api/crops/reminders", "/api/finance/cycles", "/api/finance/income",
				"/api/marketplace/listings/mine", "/api/marketplace/listings/sources", "/api/weather/alerts",
				"/api/prices/alerts", "/api/marketplace/listings/$listing/offers/mine")) {
			MvcTestResult result = send("GET", path, null, this.stranger);

			assertThat(result).as(path).hasStatusOk();
			assertThat(result).as(path)
				.bodyText()
				.doesNotContain("Test Farm\"", "Test Field", "Test Beans", "Buy seeds");
		}
		for (String path : List.of("/api/marketplace/offers/mine", "/api/marketplace/orders",
				"/api/notifications/notifications", "/api/guidance/articles/mine", "/api/inputshop/orders/received",
				"/api/inputshop/orders/mine")) {
			assertThat(send("GET", path, null, this.stranger)).as(path)
				.hasStatusOk()
				.bodyJson()
				.extractingPath("$.totalItems")
				.isEqualTo(0);
		}
	}

	private void sell(long cycle) {
		long listing = add("listing", """
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 200, 160, 5, ?, 4, 'ACTIVE') returning id
				""", this.farmer, cycle, this.beans, TODAY.plusDays(60));
		add("offer", offer(listing, "PENDING"));
		add("order", """
				insert into orders (offer_id, listing_id, farmer_id, buyer_id, quantity, unit_id, unit_price_lkr,
				                    total_amount_lkr, collection_date, status)
				values (?, ?, ?, ?, 40, 5, 150.50, 6020, ?, 'READY_FOR_COLLECTION') returning id
				""", offer(listing, "ACCEPTED"), listing, this.farmer, this.buyer, TODAY.plusDays(5));
	}

	/** The stranger is an approved dealer too, so only the wrong owner stops them. */
	private void sellSupplies() {
		for (long user : List.of(this.dealer, this.stranger)) {
			this.jdbc.update("""
					insert into verification_requests (user_id, role_id, status, decided_at)
					values (?, 3, 'APPROVED', now())
					""", user);
		}
		add("product", """
				insert into input_products (dealer_id, category_id, name, description, package_size, package_unit_id,
				                            price_lkr, stock_qty, stock_status, status)
				values (?, 4, 'Test Spade', 'Test words.', 1, 9, 1500, 5, 'IN_STOCK', 'ACTIVE') returning id
				""", this.dealer);
		add("inputOrder",
				"""
						insert into input_orders (buyer_id, dealer_id, kind, total_lkr) values (?, ?, 'ORDER', 1500) returning id
						""",
				this.farmer, this.dealer);
	}

	private long offer(long listing, String status) {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 150.50, 40, 6020, now() + interval '20 days', ?) returning id
				""", Long.class, listing, this.buyer, status);
	}

	private long file(String key, String purpose) {
		return this.jdbc.queryForObject("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				values (?, ?, 'image/jpeg', 1, ?, 'CLEAN') returning id
				""", Long.class, this.farmer, purpose, "test-" + key);
	}

	private long add(String name, String sql, Object... values) {
		return add(name, this.jdbc.queryForObject(sql, Long.class, values));
	}

	private long add(String name, long id) {
		this.ids.put(name, id);
		return id;
	}

	private Map<String, String> everything() {
		Map<String, String> rows = new LinkedHashMap<>();
		TABLES.forEach((table) -> rows.put(table,
				this.jdbc.queryForObject(
						"select coalesce(string_agg(t::text, chr(10) order by t::text), '') from " + table + " t",
						String.class)));
		return rows;
	}

	private long ownerOf(Case test) {
		return switch (test.owner()) {
			case FARMER -> this.farmer;
			case BUYER -> this.buyer;
			case DEALER -> this.dealer;
			case OFFICER -> this.officer;
		};
	}

	private MvcTestResult call(Case test, long userId) {
		String[] parts = test.endpoint().split(" ");
		String path = parts[1].replace("{cycleId}", "$cycle").replaceAll("\\{[^}]+}", "\\$" + test.id());
		return send(parts[0], path, test.body(), userId);
	}

	private MvcTestResult send(String method, String path, String body, long userId) {
		var request = this.mvc.method(HttpMethod.valueOf(method))
			.uri(fill(path))
			.header(HttpHeaders.AUTHORIZATION,
					"Bearer " + this.issuer.issue(userId, Set.of("FARMER", "BUYER", "DEALER", "OFFICER")).value());
		if (body != null) {
			request.contentType(MediaType.APPLICATION_JSON).content(fill(body).replace('\'', '"'));
		}
		return request.exchange();
	}

	/** {@code $plot} becomes the ID of the plot, and so on. */
	private String fill(String text) {
		String filled = text.replace("$planted", TODAY.minusDays(20).toString())
			.replace("$today", TODAY.toString())
			.replace("$soon", TODAY.plusDays(10).toString())
			.replace("$beans", String.valueOf(this.beans));
		// The longest names first: $listingFile is not $listing
		for (String name : this.ids.keySet().stream().sorted((a, b) -> b.length() - a.length()).toList()) {
			filled = filled.replace("$" + name, String.valueOf(this.ids.get(name)));
		}
		return filled;
	}

	/** Whose record it is. */
	enum Owner {

		FARMER, BUYER, DEALER, OFFICER

	}

	/**
	 * One call to a record that belongs to someone.
	 *
	 * @param id which of the records the path is about
	 * @param body with {@code '} for {@code "}, or null
	 * @param owner who may make this call
	 */
	record Case(String endpoint, String id, String body, Owner owner) {

		@Override
		public String toString() {
			return this.endpoint;
		}

	}

}
