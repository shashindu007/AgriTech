package lk.agritech.connect.admin;

import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.audit.AuditTestRows;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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
 * Administrators handle reports (ATC-092) and moderate listings (ATC-093): real tokens,
 * the whole security filter chain and a real database. Crops, farms and people are made
 * up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ModerationApiTests {

	private static final String PATH = "/api/admin/moderation";

	private static final String REASON = """
			{"reason": "Test reason"}
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long admin;

	private long farmer;

	private long buyer;

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.admin = this.farms.farmer();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		this.jdbc.update("insert into user_roles (user_id, role_id) values (?, 5), (?, 1), (?, 2)", this.admin,
				this.farmer, this.buyer);
		this.listing = addListing(this.farmer);
	}

	@AfterEach
	void deleteAll() {
		for (String table : List.of("reports", "moderation_actions", "notifications", "order_status_history", "orders",
				"offer_revisions", "offers", "listing_photos", "files", "produce_listings", "harvests", "crop_cycles",
				"crops", "sessions")) {
			this.jdbc.update("delete from " + table);
		}
		this.farms.deleteAll();
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "DEALER", "OFFICER" })
	void onlyAdministratorsHandleReports(String role) {
		for (String path : List.of("/counts", "/cases", "/actions", "/suspended-users", "/listings")) {
			assertThat(send(HttpMethod.GET, PATH + path, null, this.buyer, role)).hasStatus(HttpStatus.FORBIDDEN);
		}
		assertThat(send(HttpMethod.POST, PATH + "/reports/1/decision", decision("WARN"), this.buyer, role))
			.hasStatus(HttpStatus.FORBIDDEN);
		for (String path : List.of("/listings/1/show-again", "/listings/1/hide", "/listings/1/remove",
				"/users/1/lift-suspension")) {
			assertThat(send(HttpMethod.POST, PATH + path, REASON, this.buyer, role)).hasStatus(HttpStatus.FORBIDDEN);
		}
	}

	@Test
	void theQueueShowsOneCaseWithTheReasonsAndTheListing() {
		report(this.buyer, "LISTING", "FAKE");
		long newest = report(this.farms.farmer(), "LISTING", "MISLEADING");

		MvcTestResult cases = get("/cases");

		assertThat(cases).hasStatusOk();
		assertThat(cases).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(cases).bodyJson().extractingPath("$.items[0].reportId").isEqualTo((int) newest);
		assertThat(cases).bodyJson().extractingPath("$.items[0].reportCount").isEqualTo(2);
		assertThat(cases).bodyJson()
			.extractingPath("$.items[0].reports[*].reason")
			.asArray()
			.containsExactly("MISLEADING", "FAKE");
		assertThat(cases).bodyJson()
			.extractingPath("$.items[0].listings[0].listing.crop.nameEn")
			.isEqualTo("Test Beans");
		assertThat(cases).bodyJson().extractingPath("$.items[0].user.id").isEqualTo((int) this.farmer);
		assertThat(cases).bodyJson().extractingPath("$.items[0].listings[0].canHide").isEqualTo(true);
		assertThat(cases).bodyJson().extractingPath("$.items[0].canSuspend").isEqualTo(true);
		assertThat(get("/counts")).bodyJson().extractingPath("$.openCases").isEqualTo(1);
	}

	@Test
	void aWarningIsRecordedAndClosesTheCase() {
		long report = report(this.buyer, "SELLER", "ABUSE");

		assertThat(decide(report, "WARN")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(this.jdbc.queryForMap("select status, handled_by, resolution from reports"))
			.containsEntry("status", "RESOLVED")
			.containsEntry("handled_by", this.admin)
			.containsEntry("resolution", "Test reason");
		assertThat(new AuditTestRows(this.jdbc).of("users", this.farmer)).extracting(AuditTestRows.Row::action)
			.contains("USER_WARNED");
		assertThat(newsOf(this.farmer)).containsExactly("WARNED");
		assertThat(newsOf(this.buyer)).containsExactly("REPORT_REVIEWED");
		assertThat(get("/actions")).bodyJson().extractingPath("$.items[0].action").isEqualTo("WARN");
		assertThat(get("/actions")).bodyJson().extractingPath("$.items[0].reportCount").isEqualTo(1);
		assertThat(decide(report, "WARN")).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void aReportThatCameLaterStaysOpen() {
		long seen = report(this.buyer, "LISTING", "FAKE");
		report(this.farms.farmer(), "LISTING", "FAKE");

		assertThat(decide(seen, "DISMISS")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(this.jdbc.queryForList("select status from reports order by id", String.class))
			.containsExactly("DISMISSED", "OPEN");
	}

	@Test
	void aHiddenListingLeavesTheMarketAndOnlyAnAdministratorBringsItBack() {
		long offer = offer(this.listing, this.buyer);
		decide(report(this.buyer, "LISTING", "FAKE"), "HIDE_LISTING");

		assertThat(statusOf(this.listing)).isEqualTo("HIDDEN");
		assertThat(send(HttpMethod.GET, "/api/marketplace/listings/" + this.listing, null, this.buyer, "BUYER"))
			.hasStatus(HttpStatus.NOT_FOUND);
		assertThat(send(HttpMethod.POST, "/api/marketplace/offers/" + offer + "/accept", "{\"revisionNo\": 1}",
				this.farmer, "FARMER"))
			.hasStatus(HttpStatus.CONFLICT);
		assertThat(changeStatus("ACTIVE")).hasStatus(HttpStatus.CONFLICT);
		assertThat(changeStatus("CLOSED")).hasStatus(HttpStatus.CONFLICT);
		assertThat(newsOf(this.farmer)).containsExactly("LISTING_HIDDEN");
		assertThat(get("/actions")).bodyJson().extractingPath("$.items[0].canShowAgain").isEqualTo(true);

		String showAgain = PATH + "/listings/" + this.listing + "/show-again";
		assertThat(send(HttpMethod.POST, showAgain, REASON, this.admin, "ADMIN")).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(send(HttpMethod.POST, showAgain, REASON, this.admin, "ADMIN")).hasStatus(HttpStatus.CONFLICT);

		assertThat(statusOf(this.listing)).isEqualTo("PAUSED");
		assertThat(changeStatus("ACTIVE")).hasStatusOk();
		assertThat(new AuditTestRows(this.jdbc).of("produce_listings", this.listing))
			.extracting(AuditTestRows.Row::action)
			.containsExactly("LISTING_HIDDEN", "LISTING_SHOWN_AGAIN");
	}

	@Test
	void aRemovedListingIsGoneForGoodAndItsOffersEnd() {
		long harvest = makeHarvested();
		long offer = offer(this.listing, this.buyer);
		long report = report(this.buyer, "LISTING", "FAKE");

		assertThat(get("/cases")).bodyJson().extractingPath("$.items[0].listings[0].canRemove").isEqualTo(true);
		assertThat(decide(report, "REMOVE_LISTING")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(statusOf(this.listing)).isEqualTo("REMOVED");
		assertThat(offerStatus(offer)).isEqualTo("REJECTED");
		assertThat(committedOf(harvest)).isEqualTo(0);
		assertThat(newsOf(this.farmer)).containsExactly("LISTING_REMOVED");
		assertThat(newsOf(this.buyer)).containsExactlyInAnyOrder("ENDED", "REPORT_REVIEWED");
		assertThat(changeStatus("ACTIVE")).hasStatus(HttpStatus.CONFLICT);
		assertThat(moderate(this.listing, "show-again")).hasStatus(HttpStatus.CONFLICT);
		assertThat(moderate(this.listing, "remove")).hasStatus(HttpStatus.CONFLICT);
		assertThat(get("/actions")).bodyJson().extractingPath("$.items[0].action").isEqualTo("REMOVE");
		assertThat(new AuditTestRows(this.jdbc).of("produce_listings", this.listing))
			.extracting(AuditTestRows.Row::action)
			.containsExactly("LISTING_REMOVED");
	}

	@Test
	void onlyTheOffersOnTheRemovedListingEnd() {
		long other = addListing(this.buyer);
		long otherOffer = offer(other, this.farmer);

		assertThat(moderate(this.listing, "remove")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(offerStatus(otherOffer)).isEqualTo("PENDING");
		assertThat(statusOf(other)).isEqualTo("ACTIVE");
	}

	@Test
	void anOrderStaysAndItsQuantityGoesToTheHarvestWhenItIsCancelledLater() {
		long harvest = makeHarvested();
		long offer = offer(this.listing, this.buyer);
		assertThat(send(HttpMethod.POST, "/api/marketplace/offers/" + offer + "/accept", "{\"revisionNo\": 1}",
				this.farmer, "FARMER"))
			.hasStatusOk();

		assertThat(moderate(this.listing, "remove")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(offerStatus(offer)).isEqualTo("ACCEPTED");
		assertThat(this.jdbc.queryForObject("select status from orders", String.class)).isNotEqualTo("CANCELLED");
		long order = this.jdbc.queryForObject("select id from orders", Long.class);
		// The 5 kg of the order are still kept
		assertThat(committedOf(harvest)).isEqualTo(5);

		assertThat(send(HttpMethod.POST, "/api/marketplace/orders/" + order + "/cancel", REASON, this.farmer, "FARMER"))
			.hasStatusOk();

		assertThat(statusOf(this.listing)).isEqualTo("REMOVED");
		assertThat(committedOf(harvest)).isEqualTo(0);
	}

	@Test
	void aListingIsHiddenWithoutAReportAndOpenReportsStay() {
		report(this.buyer, "LISTING", "FAKE");

		assertThat(moderate(this.listing, "hide")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(statusOf(this.listing)).isEqualTo("HIDDEN");
		assertThat(newsOf(this.farmer)).containsExactly("LISTING_HIDDEN");
		assertThat(get("/counts")).bodyJson().extractingPath("$.openCases").isEqualTo(1);
		// A hidden listing can still be removed
		assertThat(moderate(this.listing, "remove")).hasStatus(HttpStatus.NO_CONTENT);
	}

	@Test
	void openReportsAboutARemovedListingAreClosedAsAlreadyHandled() {
		long report = report(this.buyer, "LISTING", "FAKE");
		assertThat(get("/cases")).bodyJson().extractingPath("$.items[0].listings[0].alreadyHandled").isEqualTo(false);
		assertThat(decide(report, "ALREADY_HANDLED")).hasStatus(HttpStatus.CONFLICT);
		moderate(this.listing, "remove");
		assertThat(get("/cases")).bodyJson().extractingPath("$.items[0].listings[0].alreadyHandled").isEqualTo(true);

		assertThat(decide(report, "ALREADY_HANDLED")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(get("/counts")).bodyJson().extractingPath("$.openCases").isEqualTo(0);
		// The removal answers the report: there is no second decision
		assertThat(get("/actions")).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(get("/actions")).bodyJson().extractingPath("$.items[0].action").isEqualTo("REMOVE");
		assertThat(get("/actions")).bodyJson().extractingPath("$.items[0].reportCount").isEqualTo(1);
		assertThat(newsOf(this.buyer)).containsExactly("REPORT_REVIEWED");
		assertThat(newsOf(this.farmer)).containsExactly("LISTING_REMOVED");
	}

	@Test
	void nobodyModeratesTheirOwnListingAndAnUnknownOneIsNotFound() {
		String remove = PATH + "/listings/" + this.listing + "/remove";

		assertThat(send(HttpMethod.POST, remove, REASON, this.farmer, "ADMIN")).hasStatus(HttpStatus.CONFLICT);
		assertThat(send(HttpMethod.POST, remove, "{\"reason\": \" \"}", this.admin, "ADMIN"))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(moderate(999_999_999, "remove")).hasStatus(HttpStatus.NOT_FOUND);

		assertThat(statusOf(this.listing)).isEqualTo("ACTIVE");
	}

	@Test
	void administratorsFindListingsByStatusAndCrop() {
		long peas = addListing(this.buyer);

		MvcTestResult all = get("/listings");
		assertThat(all).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
		assertThat(all).bodyJson().extractingPath("$.items[0].listing.id").isEqualTo((int) peas);
		MvcTestResult beans = get("/listings?status=ACTIVE&q=test bea");
		assertThat(beans).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
		assertThat(beans).bodyJson().extractingPath("$.items[0].listing.id").isEqualTo((int) this.listing);
		assertThat(beans).bodyJson().extractingPath("$.items[0].user.id").isEqualTo((int) this.farmer);
		assertThat(beans).bodyJson().extractingPath("$.items[0].canHide").isEqualTo(true);
		assertThat(beans).bodyJson().extractingPath("$.items[0].canRemove").isEqualTo(true);
		assertThat(beans).bodyJson().extractingPath("$.items[0].canShowAgain").isEqualTo(false);
		// % is a letter here, not "anything"
		assertThat(get("/listings?q=%")).bodyJson().extractingPath("$.totalItems").isEqualTo(0);

		moderate(this.listing, "hide");
		assertThat(get("/listings?status=HIDDEN")).bodyJson().extractingPath("$.items[0].canShowAgain").isEqualTo(true);
	}

	@Test
	void administratorsSeeThePhotosOfAListingInTheirOrder() {
		long second = photo(1);
		long first = photo(0);
		report(this.buyer, "LISTING", "FAKE");

		assertThat(get("/listings")).bodyJson()
			.extractingPath("$.items[0].listing.photoIds")
			.asArray()
			.containsExactly((int) first, (int) second);
		assertThat(get("/cases")).bodyJson()
			.extractingPath("$.items[0].listings[0].listing.photoIds")
			.asArray()
			.containsExactly((int) first, (int) second);
	}

	@Test
	void aDraftIsPrivate() {
		this.jdbc.update("update produce_listings set status = 'DRAFT'");

		assertThat(get("/listings")).bodyJson().extractingPath("$.totalItems").isEqualTo(0);
		assertThat(get("/listings?status=DRAFT")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(moderate(this.listing, "remove")).hasStatus(HttpStatus.CONFLICT);
	}

	@Test
	void theAdministratorChoosesWhichOfTwoReportedListingsToHide() {
		long other = addListing(this.farmer, "Test Carrots");
		report(this.buyer, "SELLER", "FAKE");
		long newest = reportAbout(other, this.farms.farmer(), "SELLER", "MISLEADING");

		assertThat(get("/cases")).bodyJson()
			.extractingPath("$.items[0].reports[*].listingId")
			.asArray()
			.containsExactly((int) other, (int) this.listing);
		assertThat(get("/cases")).bodyJson()
			.extractingPath("$.items[0].listings[*].listing.id")
			.asArray()
			.containsExactly((int) other, (int) this.listing);
		assertThat(decide(newest, "HIDE_LISTING")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(hide(newest, this.listing)).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(statusOf(this.listing)).isEqualTo("HIDDEN");
		assertThat(statusOf(other)).isEqualTo("ACTIVE");
		// The report from the other listing still waits, with the same newest report
		assertThat(this.jdbc.queryForList("select status from reports order by id", String.class))
			.containsExactly("RESOLVED", "OPEN");
		assertThat(hide(newest, this.listing)).hasStatus(HttpStatus.CONFLICT);
		assertThat(decide(newest, "REMOVE_LISTING", other)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(statusOf(other)).isEqualTo("REMOVED");
		assertThat(get("/counts")).bodyJson().extractingPath("$.openCases").isEqualTo(0);
	}

	@Test
	void aSuspendedFarmerIsOutAtOnceAndNothingStaysForSale() {
		long offer = offer(this.listing, this.buyer);
		assertThat(send(HttpMethod.GET, "/api/accounts/me", null, this.farmer, "FARMER")).hasStatusOk();

		assertThat(decide(report(this.buyer, "SELLER", "FAKE"), "SUSPEND_USER")).hasStatus(HttpStatus.NO_CONTENT);

		// The access token was not expired yet
		assertThat(send(HttpMethod.GET, "/api/farms/plots", null, this.farmer, "FARMER"))
			.hasStatus(HttpStatus.UNAUTHORIZED);
		assertThat(statusOf(this.listing)).isEqualTo("PAUSED");
		assertThat(offerStatus(offer)).isEqualTo("REJECTED");
		assertThat(newsOf(this.buyer)).contains("ENDED", "REPORT_REVIEWED");
		assertThat(get("/suspended-users")).bodyJson().extractingPath("$.items[0].reason").isEqualTo("Test reason");

		assertThat(lift(this.farmer)).hasStatus(HttpStatus.NO_CONTENT);
		assertThat(lift(this.farmer)).hasStatus(HttpStatus.CONFLICT);

		assertThat(send(HttpMethod.GET, "/api/farms/plots", null, this.farmer, "FARMER")).hasStatusOk();
		assertThat(statusOf(this.listing)).isEqualTo("PAUSED");
		assertThat(new AuditTestRows(this.jdbc).of("users", this.farmer)).extracting(AuditTestRows.Row::action)
			.containsExactly("USER_SUSPENDED", "USER_SUSPENSION_LIFTED");
	}

	@Test
	void theOpenOffersOfASuspendedBuyerAreTakenBack() {
		long ownListing = addListing(this.buyer);
		long offer = offer(this.listing, this.buyer);
		long report = reportAbout(ownListing, this.farmer, "SELLER", "ABUSE");

		assertThat(decide(report, "SUSPEND_USER")).hasStatus(HttpStatus.NO_CONTENT);

		assertThat(offerStatus(offer)).isEqualTo("WITHDRAWN");
		assertThat(newsOf(this.farmer)).contains("WITHDRAWN");
		assertThat(statusOf(this.listing)).isEqualTo("ACTIVE");
	}

	@Test
	void anAdministratorIsNotSuspendedAndNobodyDecidesAboutThemselves() {
		this.jdbc.update("insert into user_roles (user_id, role_id) values (?, 5)", this.farmer);
		long report = report(this.buyer, "SELLER", "FAKE");

		assertThat(decide(report, "SUSPEND_USER")).hasStatus(HttpStatus.CONFLICT);
		assertThat(send(HttpMethod.POST, PATH + "/reports/" + report + "/decision", decision("DISMISS"), this.farmer,
				"ADMIN"))
			.hasStatus(HttpStatus.CONFLICT);

		// Nothing of a refused decision is saved
		assertThat(this.jdbc.queryForObject("select status from reports", String.class)).isEqualTo("OPEN");
		assertThat(this.jdbc.queryForObject("select count(*) from moderation_actions", Integer.class)).isZero();
	}

	@Test
	void aDecisionNeedsAReason() {
		long report = report(this.buyer, "LISTING", "FAKE");

		assertThat(send(HttpMethod.POST, PATH + "/reports/" + report + "/decision",
				"{\"decision\": \"WARN\", \"reason\": \" \"}", this.admin, "ADMIN"))
			.hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(decide(999_999_999, "WARN")).hasStatus(HttpStatus.NOT_FOUND);
	}

	/** Only the rows: no test opens the photo. */
	private long photo(int order) {
		long fileId = this.jdbc.queryForObject("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				values (?, 'LISTING_PHOTO', 'image/jpeg', 10, ?, 'CLEAN') returning id
				""", Long.class, this.farmer, "test-" + order + ".jpg");
		this.jdbc.update("insert into listing_photos (listing_id, file_id, sort_order) values (?, ?, ?)", this.listing,
				fileId, order);
		return fileId;
	}

	private long addListing(long farmerId) {
		return addListing(farmerId, (farmerId == this.farmer) ? "Test Beans" : "Test Peas");
	}

	private long addListing(long farmerId, String cropName) {
		int crop = this.jdbc.queryForObject(
				"insert into crops (name_en, category) values (?, 'VEGETABLE') returning id", Integer.class, cropName);
		long plot = this.farms.plot(this.farms.farm(farmerId, cropName + " Farm"), "Test Field");
		long cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				values (?, ?, date '2026-12-01', date '2027-03-01') returning id
				""", Long.class, plot, crop);
		return this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				values (?, 'PLANNED', ?, ?, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE') returning id
				""", Long.class, farmerId, cycle, crop);
	}

	/** The listing is from a harvest of 100 kg then, and keeps 60 kg of it. */
	private long makeHarvested() {
		long harvest = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg, quantity_committed)
				select crop_cycle_id, date '2026-12-10', 100, 5, 100, 60 from produce_listings where id = ?
				returning id
				""", Long.class, this.listing);
		this.jdbc.update("""
				update produce_listings set listing_kind = 'HARVESTED', harvest_id = ?, crop_cycle_id = null
				where id = ?
				""", harvest, this.listing);
		return harvest;
	}

	private int committedOf(long harvestId) {
		return this.jdbc.queryForObject("select quantity_committed from harvests where id = ?", Integer.class,
				harvestId);
	}

	private MvcTestResult moderate(long listingId, String what) {
		return send(HttpMethod.POST, PATH + "/listings/" + listingId + "/" + what, REASON, this.admin, "ADMIN");
	}

	private long offer(long listingId, long buyerId) {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at)
				values (?, ?, 10, 5, 50, now() + interval '3 days') returning id
				""", Long.class, listingId, buyerId);
	}

	private long report(long reporter, String subject, String reason) {
		return reportAbout(this.listing, reporter, subject, reason);
	}

	private long reportAbout(long listingId, long reporter, String subject, String reason) {
		MvcTestResult result = send(HttpMethod.POST, "/api/admin/reports", """
				{ "listingId": %d, "subject": "%s", "reason": "%s" }
				""".formatted(listingId, subject, reason), reporter, "BUYER");
		assertThat(result).hasStatus(HttpStatus.CREATED);
		return JsonPath.<Number>read(new String(result.getResponse().getContentAsByteArray()), "$.id").longValue();
	}

	private static String decision(String decision) {
		return """
				{ "decision": "%s", "reason": "Test reason" }
				""".formatted(decision);
	}

	private MvcTestResult decide(long report, String decision) {
		return send(HttpMethod.POST, PATH + "/reports/" + report + "/decision", decision(decision), this.admin,
				"ADMIN");
	}

	private MvcTestResult hide(long report, long listingId) {
		return decide(report, "HIDE_LISTING", listingId);
	}

	private MvcTestResult decide(long report, String decision, long listingId) {
		return send(HttpMethod.POST, PATH + "/reports/" + report + "/decision", """
				{ "decision": "%s", "listingId": %d, "reason": "Test reason" }
				""".formatted(decision, listingId), this.admin, "ADMIN");
	}

	private MvcTestResult lift(long userId) {
		return send(HttpMethod.POST, PATH + "/users/" + userId + "/lift-suspension", REASON, this.admin, "ADMIN");
	}

	private MvcTestResult changeStatus(String status) {
		int version = this.jdbc.queryForObject("select version from produce_listings where id = ?", Integer.class,
				this.listing);
		return send(HttpMethod.POST, "/api/marketplace/listings/" + this.listing + "/status", """
				{ "status": "%s", "version": %d }
				""".formatted(status, version), this.farmer, "FARMER");
	}

	private String statusOf(long listingId) {
		return this.jdbc.queryForObject("select status from produce_listings where id = ?", String.class, listingId);
	}

	private String offerStatus(long offerId) {
		return this.jdbc.queryForObject("select status from offers where id = ?", String.class, offerId);
	}

	private List<String> newsOf(long userId) {
		return this.jdbc.queryForList("select params ->> 'result' from notifications where user_id = ? order by id",
				String.class, userId);
	}

	private MvcTestResult get(String path) {
		return send(HttpMethod.GET, PATH + path, null, this.admin, "ADMIN");
	}

	private MvcTestResult send(HttpMethod method, String path, String body, long userId, String role) {
		var request = this.mvc.method(method)
			.uri(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.issuer.issue(userId, Set.of(role)).value());
		return ((body != null) ? request.contentType(MediaType.APPLICATION_JSON).content(body) : request).exchange();
	}

}
