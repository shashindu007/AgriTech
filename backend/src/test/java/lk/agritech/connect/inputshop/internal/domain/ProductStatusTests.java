package lk.agritech.connect.inputshop.internal.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/** When a changed product has to be reviewed again (ATC-078). */
class ProductStatusTests {

	@ParameterizedTest
	@CsvSource({ "ACTIVE, false, ACTIVE", "ACTIVE, true, PENDING_REVIEW", "PENDING_REVIEW, false, PENDING_REVIEW",
			"REJECTED, false, PENDING_REVIEW", "REJECTED, true, PENDING_REVIEW", "HIDDEN, true, HIDDEN" })
	void theNextStatusDependsOnWhatChanged(ProductStatus now, boolean detailsChanged, ProductStatus next) {
		assertThat(now.afterChange(detailsChanged)).isEqualTo(next);
	}

	@Test
	void outOfStockIsExactlyZero() {
		assertThat(StockStatus.OUT.fits(0)).isTrue();
		assertThat(StockStatus.OUT.fits(1)).isFalse();
		assertThat(StockStatus.LOW.fits(0)).isFalse();
		assertThat(StockStatus.IN_STOCK.fits(1)).isTrue();
	}

}
