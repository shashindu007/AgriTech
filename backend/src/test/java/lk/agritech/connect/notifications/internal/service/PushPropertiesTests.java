package lk.agritech.connect.notifications.internal.service;

import lk.agritech.connect.notifications.TestPushKeys;
import lk.agritech.connect.notifications.internal.web.dto.PushSubscriptionRequest;
import lk.agritech.connect.shared.error.ConflictException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/** The keys of the server for push messages (ATC-088). */
class PushPropertiesTests {

	private static final TestPushKeys KEYS = TestPushKeys.make();

	@Test
	void takesAPairAndNeverPrintsThePrivateKey() {
		PushProperties properties = new PushProperties(KEYS.publicKey(), KEYS.privateKey());

		assertThat(properties.configured()).isTrue();
		assertThat(properties.toString()).doesNotContain(KEYS.privateKey());
	}

	@Test
	void doesNotStartWithKeysThatAreNotAPair() {
		String other = TestPushKeys.make().privateKey();
		refuses(KEYS.publicKey(), other);
		refuses(KEYS.publicKey(), "");
		refuses("", KEYS.privateKey());
		refuses("test", KEYS.privateKey());
		refuses(KEYS.publicKey(), "not base64!");
	}

	@Test
	void withoutKeysPushIsNotAvailable() {
		PushSubscriptionService service = new PushSubscriptionService(null, new PushProperties("", ""));

		assertThat(service.key().publicKey()).isNull();
		PushSubscriptionRequest request = new PushSubscriptionRequest("https://fcm.googleapis.com/test", null);
		assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> service.save(1, request));
	}

	private static void refuses(String publicKey, String privateKey) {
		assertThatIllegalArgumentException().isThrownBy(() -> new PushProperties(publicKey, privateKey))
			.withMessageContaining("not a pair")
			.satisfies((ex) -> assertThat(ex.getMessage()).doesNotContain(KEYS.privateKey()));
	}

}
