package lk.agritech.connect.marketplace;

import java.io.UnsupportedEncodingException;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.security.AccessTokenIssuer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
 * The photos of a listing (ATC-055): real tokens, the whole security filter chain and a
 * real database. Only the rows of the files are made, because no test opens their
 * content. Everything is made up.
 */
@IntegrationTest
@AutoConfigureMockMvc
class ListingPhotosApiTests {

	private static final String LISTINGS = "/api/marketplace/listings";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private AccessTokenIssuer issuer;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long farmer;

	private long buyer;

	private long harvest;

	@BeforeEach
	void createTestData() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.jdbc.update("insert into crops (name_en, category) values ('Test Beans', 'VEGETABLE')");
		this.farmer = this.farms.farmer();
		this.buyer = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.farmer, "Secret Farm"), "Secret Field");
		long cycle = this.jdbc.queryForObject("""
				insert into crop_cycles (plot_id, crop_id, planting_date, expected_harvest_date)
				select ?, id, date '2026-12-01', date '2027-03-01' from crops returning id
				""", Long.class, plotId);
		this.harvest = this.jdbc.queryForObject("""
				insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg)
				values (?, date '2026-12-10', 100, 5, 100) returning id
				""", Long.class, cycle);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from listing_photos");
		this.jdbc.update("delete from files");
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from harvests");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void photosAreOptional() {
		MvcTestResult result = create(null);

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(result).bodyJson().extractingPath("$.photoIds").asArray().isEmpty();
	}

	@Test
	void photosAreSavedInTheChosenOrder() {
		long first = photo(this.farmer);
		long second = photo(this.farmer);
		long third = photo(this.farmer);

		MvcTestResult result = create(List.of(third, first, second));

		assertThat(result).hasStatus(HttpStatus.CREATED);
		assertThat(photoIds(result, "$.photoIds")).containsExactly(third, first, second);
		assertThat(photoIds(get(LISTINGS + "/mine", this.farmer), "$[0].photoIds")).containsExactly(third, first,
				second);
		assertThat(photoIds(get(LISTINGS + "/" + id(result) + "/offers", this.farmer), "$.listing.photoIds"))
			.containsExactly(third, first, second);
	}

	@Test
	void fourPhotosAreRefused() {
		List<Long> four = List.of(photo(this.farmer), photo(this.farmer), photo(this.farmer), photo(this.farmer));

		assertRefused(create(four));
	}

	@Test
	void onlyMyOwnListingPhotosAreTaken() {
		long mine = photo(this.farmer);

		assertRefused(create(List.of(photo(this.buyer))));
		assertRefused(create(List.of(file(this.farmer, "CROP_PHOTO"))));
		assertRefused(create(List.of(mine, mine)));
		assertThat(this.jdbc.queryForObject("select count(*) from produce_listings", Integer.class)).isZero();
	}

	@Test
	void aPhotoOfAnotherListingIsRefused() {
		long used = photo(this.farmer);
		assertThat(create(List.of(used))).hasStatus(HttpStatus.CREATED);

		assertRefused(create(List.of(used)));
	}

	@Test
	void aChangeReplacesKeepsOrRemovesThePhotos() {
		long first = photo(this.farmer);
		long second = photo(this.farmer);
		long listingId = id(create(List.of(first, second)));

		assertThat(photoIds(change(listingId, ", \"photoIds\": [" + second + "]", 0), "$.photoIds"))
			.containsExactly(second);
		assertThat(photoIds(change(listingId, "", 1), "$.photoIds")).containsExactly(second);
		assertThat(photoIds(change(listingId, ", \"photoIds\": []", 2), "$.photoIds")).isEmpty();
	}

	@Test
	void buyersGetLinksOnlyWhileTheListingIsForSale() {
		long listingId = id(create(List.of(photo(this.farmer), photo(this.farmer))));
		assertThat(get(LISTINGS + "/" + listingId, this.buyer)).hasStatus(HttpStatus.NOT_FOUND);
		publish(listingId, "ACTIVE", 0);

		MvcTestResult search = get(LISTINGS, this.buyer);
		assertThat(search).bodyJson().extractingPath("$.items[0].photoUrls").asArray().hasSize(1);
		MvcTestResult details = get(LISTINGS + "/" + listingId, this.buyer);
		assertThat(details).bodyJson().extractingPath("$.photoUrls").asArray().hasSize(2);
		assertThat(details).bodyText().doesNotContain("photoIds", "fileId");

		publish(listingId, "PAUSED", 1);
		assertThat(get(LISTINGS + "/" + listingId, this.buyer)).hasStatus(HttpStatus.NOT_FOUND);
	}

	private long photo(long owner) {
		return file(owner, "LISTING_PHOTO");
	}

	private long file(long owner, String purpose) {
		return this.jdbc.queryForObject("""
				insert into files (owner_id, purpose, content_type, size_bytes, storage_key, scan_status)
				values (?, ?, 'image/jpeg', 10, ?, 'CLEAN') returning id
				""", Long.class, owner, purpose, UUID.randomUUID() + ".jpg");
	}

	private MvcTestResult create(List<Long> photoIds) {
		String photos = (photoIds != null) ? ", \"photoIds\": " + photoIds : "";
		return send(HttpMethod.POST, LISTINGS, """
				{"listingKind": "HARVESTED", "harvestId": %d, "quantity": 10%s}
				""".formatted(this.harvest, photos));
	}

	private MvcTestResult change(long listingId, String photos, int version) {
		return send(HttpMethod.PUT, LISTINGS + "/" + listingId, """
				{"quantity": 10%s, "version": %d}
				""".formatted(photos, version));
	}

	private void publish(long listingId, String status, int version) {
		assertThat(send(HttpMethod.POST, LISTINGS + "/" + listingId + "/status", """
				{"status": "%s", "version": %d}
				""".formatted(status, version))).hasStatus(HttpStatus.OK);
	}

	private MvcTestResult send(HttpMethod method, String url, String body) {
		return this.mvc.method(method)
			.uri(url)
			.header(HttpHeaders.AUTHORIZATION, token(this.farmer))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.exchange();
	}

	private MvcTestResult get(String url, long userId) {
		return this.mvc.get().uri(url).header(HttpHeaders.AUTHORIZATION, token(userId)).exchange();
	}

	private String token(long userId) {
		return "Bearer " + this.issuer.issue(userId, Set.of("FARMER")).value();
	}

	private static void assertRefused(MvcTestResult result) {
		assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("photoIds");
	}

	private static long id(MvcTestResult result) {
		return ((Number) JsonPath.read(body(result), "$.id")).longValue();
	}

	private static List<Long> photoIds(MvcTestResult result, String path) {
		List<Number> ids = JsonPath.read(body(result), path);
		return ids.stream().map(Number::longValue).toList();
	}

	private static String body(MvcTestResult result) {
		try {
			return result.getResponse().getContentAsString();
		}
		catch (UnsupportedEncodingException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
