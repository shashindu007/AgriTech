package lk.agritech.connect.notifications.internal.domain;

import lk.agritech.connect.notifications.TestPushKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** What a browser may send to get push messages (ATC-088). */
class PushRulesTests {

	@ParameterizedTest
	@ValueSource(strings = { "https://fcm.googleapis.com/fcm/send/test:1-_A",
			"https://updates.push.services.mozilla.com/wpush/v2/test", "https://web.push.apple.com/test",
			"https://wns2-test.notify.windows.com/w/?token=test%2b1" })
	void knowsTheBrowsers(String endpoint) {
		assertThat(PushRules.isPushService(endpoint)).isTrue();
	}

	/** Our server will call the address, so nobody may choose another one. */
	@ParameterizedTest
	@ValueSource(strings = { "http://fcm.googleapis.com/test", "https://example.com/test", "https://localhost/test",
			"https://127.0.0.1/test", "https://169.254.169.254/latest", "https://postgres:5432/",
			"https://fcm.googleapis.com.example.com/test", "https://example.com/fcm.googleapis.com",
			"https://example.com#.push.apple.com", "https://example.com?x=.push.apple.com",
			"https://examplepush.apple.com/test", "https://fcm.googleapis.com@example.com/test",
			"https://test@fcm.googleapis.com/test", "https://fcm.googleapis.com:8443/test",
			"https://fcm.googleapis.com/test#part", "https://example.com\\.push.apple.com/test", "fcm.googleapis.com",
			"https://fcm.googleapis.com/ test", "https://fcm.googleapis.com/ටෙස්ට්", "file:///etc/passwd", "" })
	void refusesEveryOtherAddress(String endpoint) {
		assertThat(PushRules.isPushService(endpoint)).isFalse();
	}

	@Test
	void takesOnlyARealPublicKey() {
		assertThat(PushRules.isPublicKey(TestPushKeys.make().publicKey())).isTrue();
		assertThat(PushRules.isPublicKey(TestPushKeys.notOnTheCurve())).isFalse();
		assertThat(PushRules.isPublicKey(TestPushKeys.base64(new byte[65]))).isFalse();
		assertThat(PushRules.isPublicKey("dGVzdA")).isFalse();
		assertThat(PushRules.isPublicKey("not base64!")).isFalse();
	}

	@Test
	void takesOnlyASecretOf16Bytes() {
		assertThat(PushRules.isSecret(TestPushKeys.base64(new byte[16]))).isTrue();
		assertThat(PushRules.isSecret(TestPushKeys.base64(new byte[15]))).isFalse();
		assertThat(PushRules.isSecret("not base64!")).isFalse();
	}

}
