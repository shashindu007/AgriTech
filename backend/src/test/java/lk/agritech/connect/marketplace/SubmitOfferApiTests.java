package lk.agritech.connect.marketplace;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.marketplace.events.OfferSubmitted;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A buyer sends an offer (ATC-063): real tokens, the whole security filter chain and a
 * real database. The listing has 60 kg. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class SubmitOfferApiTests {

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Colombo"));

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

	@BeforeEach
	void createListing() {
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
		assertThat(this.mvc.post()
			.uri("/api/marketplace/listings/1/offers")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("150", "20", TODAY.toString(), null))
			.exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "FARMER", "DEALER", "OFFICER", "ADMIN" })
	void onlyBuyersSendOffers(String role) {
		assertThat(send(this.buyer, role, body("150", "20", TODAY.toString(), null))).hasStatus(HttpStatus.FORBIDDEN);
		assertThat(offers()).isZero();
	}

	@Test
	void theOfferRecordsPriceQuantityExpiryAndNotes() {
		LocalDate lastDay = TODAY.plusDays(7);

		MvcTestResult result = submit("150.50", "20.5", lastDay.toString(), "  I can collect on Monday.\\nThank you. ");

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.pricePerUnit").isEqualTo(150.5);
		assertThat(result).bodyJson().extractingPath("$.quantity").isEqualTo(20.5);
		assertThat(result).bodyJson().extractingPath("$.unit.nameEn").isEqualTo("Kilogram");
		assertThat(result).bodyJson().extractingPath("$.totalValue").isEqualTo(3085.25);
		assertThat(result).bodyJson().extractingPath("$.expiresAt").isEqualTo(lastDay + "T18:29:59Z");
		assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("I can collect on Monday.\nThank you.");
		assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("PENDING");

		Map<String, Object> saved = this.jdbc.queryForMap("select * from offers");
		assertThat(saved).containsEntry("listing_id", this.listing)
			.containsEntry("buyer_id", this.buyer)
			.containsEntry("total_value", new BigDecimal("3085.25"))
			.containsEntry("status", "PENDING")
			.containsEntry("revision_no", 1);
	}

	@Test
	void theFirstVersionIsKeptForTheRecord() {
		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);

		assertThat(this.jdbc.queryForObject("""
				select count(*) from offer_revisions r join offers o on o.id = r.offer_id
				where r.revision_no = 1 and r.changed_by = ? and r.price_per_unit = 150 and r.quantity = 20
				  and r.expires_at = o.expires_at and r.notes is null
				""", Integer.class, this.buyer)).isOne();
	}

	@Test
	void theOtherModulesHearAboutTheOffer() {
		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);

		long offerId = this.jdbc.queryForObject("select id from offers", Long.class);
		assertThat(this.events.stream(OfferSubmitted.class))
			.containsExactly(new OfferSubmitted(offerId, this.listing, this.farmer, this.buyer));
	}

	@Test
	void anOfferKeepsNoProduce() {
		assertThat(submit("150", "60", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);

		assertThat(this.jdbc.queryForObject("select quantity_available from produce_listings", BigDecimal.class))
			.isEqualByComparingTo("60");
	}

	@Test
	void moreThanWhatIsLeftIsRefused() {
		this.jdbc.update("update produce_listings set quantity_available = 15");

		MvcTestResult result = submit("150", "15.001", TODAY.toString(), null);

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("CONFLICT");
		assertThat(result).bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("Only 15 Kilogram is left. Lower the quantity.");
		assertThat(offers()).isZero();
		assertThat(this.events.stream(OfferSubmitted.class)).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({ "9.999, 400", "10, 201" })
	void theQuantityIsAtLeastTheMinimumOfTheListing(String quantity, int status) {
		this.jdbc.update("update produce_listings set min_order_qty = 10");

		assertThat(submit("150", quantity, TODAY.toString(), null)).hasStatus(status);
	}

	@Test
	void piecesAreWholeNumbers() {
		this.jdbc.update("update produce_listings set unit_id = (select id from units where kind = 'COUNT' limit 1)");

		assertThat(errorField(submit("150", "2.5", TODAY.toString(), null))).isEqualTo("quantity");
		assertThat(submit("150", "2", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void theLastDayIsTodayToThirtyDaysFromNow() {
		assertThat(errorField(submit("150", "20", TODAY.minusDays(1).toString(), null))).isEqualTo("lastDay");
		assertThat(errorField(submit("150", "20", TODAY.plusDays(31).toString(), null))).isEqualTo("lastDay");
		assertThat(submit("150", "20", TODAY.plusDays(30).toString(), null)).hasStatus(HttpStatus.CREATED);
	}

	@ParameterizedTest
	@CsvSource({ "0, 20, pricePerUnit", "-5, 20, pricePerUnit", "1.005, 20, pricePerUnit",
			"9999999999, 20, pricePerUnit", "150, 0, quantity", "150, -1, quantity", "150, 1.0005, quantity" })
	void wrongNumbersAreRefused(String price, String quantity, String field) {
		assertThat(errorField(submit(price, quantity, TODAY.toString(), null))).isEqualTo(field);
		assertThat(offers()).isZero();
	}

	@Test
	void priceQuantityAndLastDayAreNeeded() {
		MvcTestResult result = send(this.buyer, "BUYER", "{}");

		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson()
			.extractingPath("$.errors[*].field")
			.asArray()
			.containsExactlyInAnyOrder("pricePerUnit", "quantity", "lastDay");
	}

	@Test
	void theNotesHaveALimitAndNoNullCharacter() {
		assertThat(errorField(submit("150", "20", TODAY.toString(), "a".repeat(501)))).isEqualTo("notes");
		assertThat(errorField(submit("150", "20", TODAY.toString(), "a\\u0000b"))).isEqualTo("notes");
		assertThat(submit("150", "20", TODAY.toString(), "a".repeat(500))).hasStatus(HttpStatus.CREATED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "PAUSED", "SOLD_OUT", "CLOSED", "REMOVED" })
	void onlyAnActiveListingTakesOffers(String status) {
		this.jdbc.update("update produce_listings set status = ?", status);

		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void aListingThatIsNotThereIs404() {
		this.listing = 999_999_999L;

		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void noOfferOnTheOwnListing() {
		MvcTestResult result = send(this.farmer, "BUYER", body("150", "20", TODAY.toString(), null));

		assertThat(result).hasStatus(HttpStatus.CONFLICT);
		assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("OWN_LISTING");
	}

	@Test
	void oneOpenOfferPerBuyerAndListing() {
		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);

		MvcTestResult second = submit("160", "20", TODAY.toString(), null);
		assertThat(second).hasStatus(HttpStatus.CONFLICT);
		assertThat(second).bodyJson().extractingPath("$.code").isEqualTo("OFFER_EXISTS");
		assertThat(send(this.farms.farmer(), "BUYER", body("160", "20", TODAY.toString(), null)))
			.hasStatus(HttpStatus.CREATED);
	}

	@ParameterizedTest
	@ValueSource(strings = { "ACCEPTED", "REJECTED", "EXPIRED", "WITHDRAWN" })
	void anotherOfferIsPossibleAfterTheFirstOneIsClosed(String status) {
		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);
		this.jdbc.update("update offers set status = ?", status);

		assertThat(submit("160", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void anOfferThatIsOverDoesNotBlockANewOne() {
		assertThat(submit("150", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);
		this.jdbc.update("update offers set expires_at = now() - interval '1 minute'");

		assertThat(submit("160", "20", TODAY.toString(), null)).hasStatus(HttpStatus.CREATED);
		assertThat(this.jdbc.queryForList("select status from offers order by id", String.class))
			.containsExactly("EXPIRED", "PENDING");
	}

	@Test
	void twoOffersAtTheSameMomentSaveOnlyOne() {
		List<Integer> answers = Stream
			.generate(() -> CompletableFuture
				.supplyAsync(() -> submit("150", "20", TODAY.toString(), null).getResponse().getStatus()))
			.limit(5)
			.toList()
			.stream()
			.map(CompletableFuture::join)
			.toList();

		assertThat(answers).containsExactlyInAnyOrder(201, 409, 409, 409, 409);
		assertThat(offers()).isOne();
	}

	private int offers() {
		return this.jdbc.queryForObject("select count(*) from offers", Integer.class);
	}

	private static String errorField(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		try {
			List<String> fields = JsonPath.read(result.getResponse().getContentAsString(), "$.errors[*].field");
			assertThat(fields).hasSize(1);
			return fields.getFirst();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private MvcTestResult submit(String price, String quantity, String lastDay, String notes) {
		return send(this.buyer, "BUYER", body(price, quantity, lastDay, notes));
	}

	/** The notes are JSON text, so a new line is written as \n. */
	private static String body(String price, String quantity, String lastDay, String notes) {
		return """
				{ "pricePerUnit": %s, "quantity": %s, "lastDay": "%s", "notes": %s }
				""".formatted(price, quantity, lastDay, (notes != null) ? '"' + notes + '"' : null);
	}

	private MvcTestResult send(long userId, String role, String body) {
		String token = this.issuer.issue(userId, Set.of(role)).value();
		return this.mvc.post()
			.uri("/api/marketplace/listings/{id}/offers", this.listing)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

}
