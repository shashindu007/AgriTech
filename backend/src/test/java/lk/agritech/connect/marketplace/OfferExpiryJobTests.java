package lk.agritech.connect.marketplace;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.marketplace.events.OfferExpiring;
import lk.agritech.connect.marketplace.internal.job.OfferExpiryJob;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.jobrunr.storage.StorageProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * The jobs for offers whose time is over or almost over (ATC-067), with a real database,
 * because the row locks are the point. Nothing runs on a timer during tests: the tests
 * call the jobs. Crops, farms and people are made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
@RecordApplicationEvents
class OfferExpiryJobTests {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	@Autowired
	private OfferExpiryJob job;

	@Autowired
	private StorageProvider jobs;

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

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.farmer = this.farms.farmer();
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
		this.jdbc.update("delete from order_status_history");
		this.jdbc.update("delete from orders");
		this.jdbc.update("delete from offer_revisions");
		this.jdbc.update("delete from offers");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void bothJobsArePlannedInSriLankaTime() {
		assertThat(this.jobs.getRecurringJobs()).filteredOn((planned) -> planned.getId().startsWith("offers-"))
			.extracting((planned) -> planned.getId(), (planned) -> planned.getScheduleExpression(),
					(planned) -> planned.getZoneId())
			.containsExactlyInAnyOrder(tuple("offers-expire", "0 * * * *", "Asia/Colombo"),
					tuple("offers-ending-today", "0 8 * * *", "Asia/Colombo"));
	}

	@Test
	void anOfferWhoseTimeIsOverBecomesExpired() {
		long over = offer(Instant.now().minusSeconds(1), "PENDING");

		this.job.expire();

		assertThat(status(over)).isEqualTo("EXPIRED");
	}

	@Test
	void anOfferThatIsStillOpenStaysOpen() {
		long open = offer(Instant.now().plusSeconds(60), "PENDING");

		this.job.expire();

		assertThat(status(open)).isEqualTo("PENDING");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ACCEPTED", "REJECTED", "WITHDRAWN" })
	void anOfferThatIsAlreadyClosedKeepsItsStatus(String closed) {
		long offer = offer(Instant.now().minusSeconds(60), closed);

		this.job.expire();

		assertThat(status(offer)).isEqualTo(closed);
	}

	@Test
	void theSecondRunChangesNothing() {
		long over = offer(Instant.now().minusSeconds(1), "PENDING");
		this.job.expire();
		Object closedAt = updatedAt(over);

		this.job.expire();

		assertThat(status(over)).isEqualTo("EXPIRED");
		assertThat(updatedAt(over)).isEqualTo(closedAt);
	}

	@Test
	void theJobNeverChangesAnAnswerThatIsBeingSaved() {
		long offer = offer(Instant.now().minusSeconds(1), "PENDING");

		CompletableFuture<Void> run = new TransactionTemplate(this.transactions).execute((transaction) -> {
			this.jdbc.update("update offers set status = 'ACCEPTED' where id = ?", offer);
			CompletableFuture<Void> started = CompletableFuture.runAsync(this.job::expire);
			// It sees the old PENDING, and has to wait for the answer
			assertThat(started).failsWithin(Duration.ofMillis(500));
			return started;
		});

		assertThat(run).succeedsWithin(Duration.ofSeconds(10));
		assertThat(status(offer)).isEqualTo("ACCEPTED");
	}

	@RepeatedTest(5)
	void anOfferIsAcceptedOrExpiredButNotBoth() {
		long offer = offer(Instant.now().plusMillis(30), "PENDING");

		CompletableFuture<Integer> accept = CompletableFuture.supplyAsync(() -> accept(offer));
		while (!accept.isDone()) {
			this.job.expire();
		}
		boolean accepted = accept.join() == 200;
		assertThat(accept.join()).isIn(200, 409);
		this.jdbc.queryForList("select pg_sleep(0.05)");
		this.job.expire();

		assertThat(status(offer)).isEqualTo(accepted ? "ACCEPTED" : "EXPIRED");
		assertThat(this.jdbc.queryForObject("select count(*) from orders", Integer.class)).isEqualTo(accepted ? 1 : 0);
	}

	@Test
	void theBuyerCanHearThatTheOfferEndsToday() {
		Instant endOfToday = endOfDay(0);
		long buyer = this.farms.farmer();
		long offer = offer(buyer, endOfToday, "PENDING");

		this.job.tellEndingToday();

		assertThat(this.events.stream(OfferExpiring.class))
			.containsExactly(new OfferExpiring(offer, this.listing, this.farmer, buyer, endOfToday));
	}

	@Test
	void nobodyHearsAboutOffersThatEndLaterOrAreClosed() {
		offer(endOfDay(1), "PENDING");
		offer(endOfDay(0), "ACCEPTED");
		offer(endOfDay(0), "WITHDRAWN");
		offer(Instant.now().minusSeconds(1), "PENDING");

		this.job.tellEndingToday();

		assertThat(this.events.stream(OfferExpiring.class)).isEmpty();
	}

	private int accept(long offerId) {
		String token = this.issuer.issue(this.farmer, Set.of("FARMER")).value();
		return this.mvc.post()
			.uri("/api/marketplace/offers/" + offerId + "/accept")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{ \"revisionNo\": 1 }")
			.exchange()
			.getResponse()
			.getStatus();
	}

	private long offer(Instant expiresAt, String status) {
		return offer(this.farms.farmer(), expiresAt, status);
	}

	private long offer(long buyerId, Instant expiresAt, String status) {
		return this.jdbc.queryForObject("""
				insert into offers (listing_id, buyer_id, price_per_unit, quantity, total_value, expires_at, status)
				values (?, ?, 100, 10, 1000, ?, ?) returning id
				""", Long.class, this.listing, buyerId, expiresAt.atOffset(ZoneOffset.UTC), status);
	}

	private String status(long offerId) {
		return this.jdbc.queryForObject("select status from offers where id = ?", String.class, offerId);
	}

	private Object updatedAt(long offerId) {
		return this.jdbc.queryForObject("select updated_at from offers where id = ?", Object.class, offerId);
	}

	/** The last second of a day in Sri Lanka, as every offer has it. */
	private static Instant endOfDay(int daysFromToday) {
		return LocalDate.now(SRI_LANKA)
			.plusDays(daysFromToday)
			.atTime(LocalTime.of(23, 59, 59))
			.atZone(SRI_LANKA)
			.toInstant();
	}

}
