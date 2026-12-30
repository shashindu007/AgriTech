package lk.agritech.connect.notifications.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.util.Base64URL;
import lk.agritech.connect.notifications.TestPushKeys;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries.Browser;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/** The encryption of push messages (ATC-088). */
class PushMessageEncryptorTests {

	/** The keys and the result are the example in RFC 8291, section 5. */
	private static final Browser EXAMPLE = new Browser(1, "https://push.example.net/push/test",
			"BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4",
			"BTBZMqHH6r4Tts7J_aSIgg");

	@Test
	void givesTheResultOfTheExampleInTheStandard() throws GeneralSecurityException {
		ECKey ours = PushKeys
			.read("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8")
			.d(new Base64URL("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw"))
			.build();

		byte[] message = PushMessageEncryptor.encrypt(
				"When I grow up, I want to be a watermelon".getBytes(StandardCharsets.UTF_8), EXAMPLE,
				Base64.getUrlDecoder().decode("DGv6ra1nlYgDCS1FRnbzlw"), ours);

		assertThat(TestPushKeys.base64(message))
			.isEqualTo("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6T"
					+ "lzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
	}

	@Test
	void theSameTextNeverLooksTheSame() throws GeneralSecurityException {
		byte[] text = "test".getBytes(StandardCharsets.UTF_8);

		assertThat(PushMessageEncryptor.encrypt(text, EXAMPLE))
			.isNotEqualTo(PushMessageEncryptor.encrypt(text, EXAMPLE));
	}

	@Test
	void theLongestMessageFitsInWhatEveryPushServiceTakes() throws GeneralSecurityException {
		assertThat(PushMessageEncryptor.encrypt(new byte[PushMessageEncryptor.MOST_BYTES], EXAMPLE)).hasSize(4096);
		assertThatIllegalArgumentException()
			.isThrownBy(() -> PushMessageEncryptor.encrypt(new byte[PushMessageEncryptor.MOST_BYTES + 1], EXAMPLE));
	}

}
