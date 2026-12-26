package lk.agritech.connect.admin;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Users report a listing or its seller (ATC-062): real tokens, the whole security filter
 * chain and a real database. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ReportApiTests {

	private static final String REPORTS = "/api/admin/reports";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		this.jdbc.update("insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE')");
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Test Farm"), "Test Field");
		this.jdbc.update("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select ?, id, date '2026-12-01', date '2027-03-01' from crops
				""", plotId);
		this.listing = addListing();
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from reports");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void noTokenIs401() {
		assertThat(this.mvc.post()
			.uri(REPORTS)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("LISTING", "FAKE", null))
			.exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "BUYER", "DEALER", "OFFICER", "ADMIN" })
	void everySignedInUserMayReport(String role) {
		assertThat(send(this.buyer, role, body("LISTING", "FAKE", null))).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void nobodyReadsReportsHere() {
		String token = this.issuer.issue(this.buyer, Set.of("BUYER")).value();

		assertThat(this.mvc.get().uri(REPORTS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange())
			.hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
	}

	@Test
	void aReportRecordsTheReasonAndTheListing() {
		assertThat(report("LISTING", "MISLEADING", "\"  The photo shows other produce. \""))
			.hasStatus(HttpStatus.CREATED);

		assertThat(saved()).containsEntry("reporter_id", this.buyer)
			.containsEntry("target_type", "LISTING")
			.containsEntry("target_id", this.listing)
			.containsEntry("listing_id", null)
			.containsEntry("reason", "MISLEADING")
			.containsEntry("details", "The photo shows other produce.")
			.containsEntry("status", "OPEN");
	}

	@Test
	void aReportAboutTheSellerRecordsTheUserAndTheListingButDoesNotTellWhoItIs() {
		MvcTestResult result = report("SELLER", "ABUSE", null);

		assertThat(result).hasStatus(HttpStatus.CREATED);
		long id = this.jdbc.queryForObject("select id from reports", Long.class);
		assertThat(result).bodyJson().isStrictlyEqualTo("{ \"id\": " + id + " }");
		assertThat(saved()).containsEntry("target_type", "USER")
			.containsEntry("target_id", this.farmer)
			.containsEntry("listing_id", this.listing);
	}

	@ParameterizedTest
	@ValueSource(strings = { "null", "\"\"", "\"   \"" })
	void somethingElseNeedsAnExplanation(String details) {
		MvcTestResult result = report("LISTING", "OTHER", details);

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("details");
		assertThat(report("LISTING", "OTHER", "\"Something is wrong.\"")).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void theReasonAndTheSubjectAreNeeded() {
		MvcTestResult result = send(this.buyer, "BUYER", "{}");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("listingId", "subject", "reason");
		assertThat(report("USER", "FAKE", null)).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(report("LISTING", "BORING", null)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@ParameterizedTest
	@CsvSource({ "1000, 201", "1001, 400" })
	void theDetailsHaveALimit(int length, int status) {
		assertThat(report("LISTING", "FAKE", '"' + "a".repeat(length) + '"')).hasStatus(status);
	}

	@Test
	void aNullCharacterIsRefused() {
		assertThat(report("LISTING", "FAKE", "\"a\\u0000b\"")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "PAUSED", "SOLD_OUT", "CLOSED", "HIDDEN", "REMOVED" })
	void aListingThatBuyersCannotSeeIsNotFound(String status) {
		this.jdbc.update("update produce_listings set status = ?", status);

		assertThat(report("LISTING", "FAKE", null)).hasStatus(HttpStatus.NOT_FOUND);
		assertThat(report("SELLER", "FAKE", null)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@ParameterizedTest
	@ValueSource(strings = { "LISTING", "SELLER" })
	void nobodyReportsTheirOwnListing(String subject) {
		MvcTestResult result = send(this.farmer, "FARMER", body(subject, "FAKE", null));

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
	}

	@Test
	void oneOpenReportAboutTheSameThing() {
		assertThat(report("LISTING", "FAKE", null)).hasStatus(HttpStatus.CREATED);

		MvcTestResult second = report("LISTING", "ABUSE", null);
		assertThat(second).hasStatus(HttpStatus.CONFLICT);
		assertThat(second).bodyJson().extractingPath("$.code").isEqualTo("REPORT_EXISTS");
		// The seller is something else, and so is the report of another user
		assertThat(report("SELLER", "FAKE", null)).hasStatus(HttpStatus.CREATED);
		assertThat(send(this.farms.farmer(), "BUYER", body("LISTING", "FAKE", null))).hasStatus(HttpStatus.CREATED);
	}

	@ParameterizedTest
	@CsvSource({ "IN_REVIEW, 409", "RESOLVED, 201", "DISMISSED, 201" })
	void aNewReportIsPossibleAfterTheFirstOneIsHandled(String status, int answer) {
		assertThat(report("LISTING", "FAKE", null)).hasStatus(HttpStatus.CREATED);
		this.jdbc.update("update reports set status = ?", status);

		assertThat(report("LISTING", "FAKE", null)).hasStatus(answer);
	}

	/** A refused second report would show that both listings have the same seller. */
	@Test
	void aSellerCanBeReportedOnceFromEachListing() {
		long first = this.listing;
		assertThat(report("SELLER", "FAKE", "\"About the first.\"")).hasStatus(HttpStatus.CREATED);
		long second = addListing();
		this.listing = second;

		assertThat(report("SELLER", "ABUSE", "\"About the second.\"")).hasStatus(HttpStatus.CREATED);
		assertThat(this.jdbc.queryForList("select target_id, listing_id, details from reports order by id"))
			.containsExactly(Map.of("target_id", this.farmer, "listing_id", first, "details", "About the first."),
					Map.of("target_id", this.farmer, "listing_id", second, "details", "About the second."));

		MvcTestResult again = report("SELLER", "FAKE", null);
		assertThat(again).hasStatus(HttpStatus.CONFLICT);
		assertThat(again).bodyJson().extractingPath("$.code").isEqualTo("REPORT_EXISTS");
	}

	@ParameterizedTest
	@ValueSource(strings = { "LISTING", "SELLER" })
	void reportsAtTheSameMomentSaveOnlyOne(String subject) {
		List<Integer> answers = Stream
			.generate(
					() -> CompletableFuture.supplyAsync(() -> report(subject, "FAKE", null).getResponse().getStatus()))
			.limit(5)
			.toList()
			.stream()
			.map(CompletableFuture::join)
			.toList();

		assertThat(answers).containsExactlyInAnyOrder(201, 409, 409, 409, 409);
	}

	private Map<String, Object> saved() {
		return this.jdbc.queryForMap("select * from reports");
	}

	private MvcTestResult report(String subject, String reason, String details) {
		return send(this.buyer, "BUYER", body(subject, reason, details));
	}

	/** The details are JSON: a text in quotes, or null. */
	private String body(String subject, String reason, String details) {
		return """
				{ "listingId": %d, "subject": "%s", "reason": "%s", "details": %s }
				""".formatted(this.listing, subject, reason, details);
	}

	private MvcTestResult send(long userId, String role, String body) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		return this.mvc.post()
			.uri(REPORTS)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	/** An active listing of the farmer. */
	private long addListing() {
		return this.jdbc.queryForObject("""
				insert into produce_listings (farmer_id, listing_kind, crop_cycle_id, crop_id, quantity_total,
				                              quantity_available, unit_id, ready_date, district_id, status)
				select ?, 'PLANNED', id, crop_id, 60, 60, 5, date '2099-03-01', 4, 'ACTIVE' from crop_cycles
				returning id
				""", Long.class, this.farmer);
	}

}
