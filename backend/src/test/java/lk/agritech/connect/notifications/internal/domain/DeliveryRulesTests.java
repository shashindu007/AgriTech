package lk.agritech.connect.notifications.internal.domain;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** How long to wait before an email is tried again (ATC-087). */
class DeliveryRulesTests {

	@Test
	void waitsLongerEachTimeAndThenStops() {
		assertThat(DeliveryRules.waitAfter(1)).contains(Duration.ofMinutes(1));
		assertThat(DeliveryRules.waitAfter(2)).contains(Duration.ofMinutes(5));
		assertThat(DeliveryRules.waitAfter(3)).contains(Duration.ofMinutes(30));
		assertThat(DeliveryRules.waitAfter(4)).contains(Duration.ofHours(2));
		assertThat(DeliveryRules.waitAfter(5)).isEmpty();
		// After a crash the number can be higher than what we tried
		assertThat(DeliveryRules.waitAfter(9)).isEmpty();
	}

}
