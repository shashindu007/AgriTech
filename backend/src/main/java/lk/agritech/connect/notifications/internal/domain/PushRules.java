package lk.agritech.connect.notifications.internal.domain;

import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.nimbusds.jose.crypto.utils.ECChecks;
import com.nimbusds.jose.jwk.Curve;

/**
 * What a browser may send us to receive push messages (ATC-088).
 */
public final class PushRules {

	/** Phone, tablet and computer, each with some browsers. */
	public static final int MOST_PER_USER = 10;

	private static final int KEY_BYTES = 65;

	private static final int SECRET_BYTES = 16;

	/** Google: Chrome, Edge on Android, Opera and Samsung. Mozilla: Firefox. */
	private static final Set<String> HOSTS = Set.of("fcm.googleapis.com", "updates.push.services.mozilla.com");

	/** Apple: Safari. Microsoft: Edge on Windows. */
	private static final List<String> HOST_ENDINGS = List.of(".push.apple.com", ".notify.windows.com");

	private PushRules() {
	}

	/**
	 * Our server will send requests to this address, so it has to belong to the push
	 * service of a browser. Any other address could point into our own network.
	 */
	public static boolean isPushService(String endpoint) {
		if (!StandardCharsets.US_ASCII.newEncoder().canEncode(endpoint)) {
			return false;
		}
		URI address;
		try {
			address = URI.create(endpoint);
		}
		catch (IllegalArgumentException ex) {
			return false;
		}
		String host = address.getHost();
		return "https".equals(address.getScheme()) && host != null && address.getUserInfo() == null
				&& address.getPort() == -1 && address.getFragment() == null
				&& (HOSTS.contains(host) || HOST_ENDINGS.stream().anyMatch(host::endsWith));
	}

	/**
	 * Whether this is a public key for P-256: 65 bytes, which begin with 4, and a point
	 * of the curve. With another point an attacker could learn about our key.
	 */
	public static boolean isPublicKey(String base64) {
		return decode(base64).filter((bytes) -> bytes.length == KEY_BYTES && bytes[0] == 4)
			.filter((bytes) -> ECChecks.isPointOnCurve(new BigInteger(1, Arrays.copyOfRange(bytes, 1, 33)),
					new BigInteger(1, Arrays.copyOfRange(bytes, 33, KEY_BYTES)), Curve.P_256.toECParameterSpec()))
			.isPresent();
	}

	public static boolean isSecret(String base64) {
		return decode(base64).filter((bytes) -> bytes.length == SECRET_BYTES).isPresent();
	}

	private static Optional<byte[]> decode(String base64) {
		try {
			return Optional.of(Base64.getUrlDecoder().decode(base64));
		}
		catch (IllegalArgumentException ex) {
			return Optional.empty();
		}
	}

}
