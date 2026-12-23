package lk.agritech.connect.marketplace.internal.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import lk.agritech.connect.IntegrationTest;
import lk.agritech.connect.farms.FarmsTestData;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * No over-selling (ATC-061), with a real database because the row lock is the point. The
 * listing has 60 kg. Crops, farms and people are made up.
 */
@IntegrationTest
class ListingStockServiceTests {

	@Autowired
	private ListingStockService stock;

	@Autowired
	private TransactionTemplate transaction;

	@Autowired
	private JdbcTemplate jdbc;

	private FarmsTestData farms;

	private long me;

	private long listing;

	@BeforeEach
	void createListing() {
		this.farms = new FarmsTestData(this.jdbc);
		deleteAll();
		this.me = this.farms.farmer();
		long plotId = this.farms.plot(this.farms.farm(this.me, "Test Farm"), "Test Field");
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
				""", Long.class, this.me, cycleId, beans);
	}

	@AfterEach
	void deleteAll() {
		this.jdbc.update("delete from produce_listings");
		this.jdbc.update("delete from crop_cycles");
		this.jdbc.update("delete from crops");
		this.farms.deleteAll();
	}

	@Test
	void aSaleLowersWhatIsAvailableButNotTheTotal() {
		sell("15.5");

		assertThat(available()).isEqualByComparingTo("44.5");
		assertThat(this.jdbc.queryForObject("select quantity_total from produce_listings", BigDecimal.class))
			.isEqualByComparingTo("60");
		assertThat(status()).isEqualTo("ACTIVE");
		// An edit form that was opened before the sale is refused
		assertThat(this.jdbc.queryForObject("select version from produce_listings", Integer.class)).isOne();
	}

	@Test
	void sellingTheLastPartMakesTheListingSoldOut() {
		sell("40");
		sell("20");

		assertThat(available()).isEqualByComparingTo("0");
		assertThat(status()).isEqualTo("SOLD_OUT");
		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> sell("1"));
	}

	@Test
	void moreThanWhatIsLeftIsNotSold() {
		sell("45");

		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> sell("15.001"))
			.withMessage("Only 15 Kilogram of this listing is left.");
		assertThat(available()).isEqualByComparingTo("15");
	}

	@Test
	void salesAtTheSameMomentNeverSellMoreThanThereIs() {
		List<Boolean> sold = Stream.generate(() -> CompletableFuture.supplyAsync(() -> {
			try {
				sell("25");
				return true;
			}
			catch (ConflictException ex) {
				return false;
			}
		})).limit(6).toList().stream().map(CompletableFuture::join).toList();

		// 60 kg is enough for two sales of 25 kg
		assertThat(sold).containsExactlyInAnyOrder(true, true, false, false, false, false);
		assertThat(available()).isEqualByComparingTo("10");
	}

	@Test
	void theQuantityIsBackWhenTheRestOfTheSaleFails() {
		assertThatExceptionOfType(IllegalStateException.class)
			.isThrownBy(() -> this.transaction.executeWithoutResult((status) -> {
				this.stock.sell(this.listing, this.me, new BigDecimal("60"));
				throw new IllegalStateException("The order could not be saved");
			}));

		assertThat(available()).isEqualByComparingTo("60");
		assertThat(status()).isEqualTo("ACTIVE");
	}

	@Test
	void aSaleNeedsTheTransactionOfTheOffer() {
		assertThatExceptionOfType(IllegalTransactionStateException.class)
			.isThrownBy(() -> this.stock.sell(this.listing, this.me, BigDecimal.TEN));
	}

	@Test
	void aPausedListingCanStillBeSold() {
		this.jdbc.update("update produce_listings set status = 'PAUSED'");
		sell("10");

		assertThat(available()).isEqualByComparingTo("50");
		assertThat(status()).isEqualTo("PAUSED");
	}

	@ParameterizedTest
	@ValueSource(strings = { "DRAFT", "SOLD_OUT", "CLOSED", "REMOVED" })
	void otherListingsAreNotForSale(String status) {
		this.jdbc.update("update produce_listings set status = ?", status);

		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> sell("10"));
		assertThat(available()).isEqualByComparingTo("60");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-10" })
	void theQuantityIsAboveZero(String quantity) {
		assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> sell(quantity));
		assertThat(available()).isEqualByComparingTo("60");
	}

	@ParameterizedTest
	@ValueSource(strings = { "59.9996", "0.0004", "10.1234" })
	void moreThanThreeDecimalsAreNotSold(String quantity) {
		// The database would round these, so the listing and the order would not match
		assertThatExceptionOfType(InvalidInputException.class).isThrownBy(() -> sell(quantity))
			.satisfies((ex) -> assertThat(ex.errors()).singleElement()
				.satisfies((error) -> assertThat(error.message()).isEqualTo("Enter a number with up to 3 decimals.")));
		assertThat(available()).isEqualByComparingTo("60");
		assertThat(status()).isEqualTo("ACTIVE");
	}

	@Test
	void threeDecimalsAreSoldAndZerosAtTheEndDoNotCount() {
		sell("0.001");
		sell("9.99900");

		assertThat(available()).isEqualByComparingTo("50");
	}

	@Test
	void piecesAreSoldWhole() {
		this.jdbc.update("update produce_listings set unit_id = 9");

		assertThatExceptionOfType(InvalidInputException.class).isThrownBy(() -> sell("1.5"))
			.satisfies((ex) -> assertThat(ex.errors()).singleElement()
				.satisfies((error) -> assertThat(error.message()).isEqualTo("Enter a whole number of pieces.")));
		assertThat(available()).isEqualByComparingTo("60");

		sell("2.0");
		assertThat(available()).isEqualByComparingTo("58");
	}

	@Test
	void theListingOfAnotherFarmerIsNotFound() {
		long other = this.farms.farmer();

		assertThatExceptionOfType(NotFoundException.class).isThrownBy(() -> this.transaction
			.executeWithoutResult((status) -> this.stock.sell(this.listing, other, BigDecimal.TEN)));
		assertThat(available()).isEqualByComparingTo("60");
	}

	private void sell(String quantity) {
		this.transaction
			.executeWithoutResult((status) -> this.stock.sell(this.listing, this.me, new BigDecimal(quantity)));
	}

	private BigDecimal available() {
		return this.jdbc.queryForObject("select quantity_available from produce_listings", BigDecimal.class);
	}

	private String status() {
		return this.jdbc.queryForObject("select status from produce_listings", String.class);
	}

}
