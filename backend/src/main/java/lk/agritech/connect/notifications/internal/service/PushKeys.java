package lk.agritech.connect.notifications.internal.service;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;

import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.util.Base64URL;

/**
 * Public keys as Web Push writes them (ATC-088): a 4, then 32 bytes each for the two
 * coordinates of a point on the curve P-256.
 */
final class PushKeys {

	static final int BYTES = 65;

	private static final int COORDINATE_BYTES = 32;

	private PushKeys() {
	}

	/**
	 * @param base64 a key that
	 * {@link lk.agritech.connect.notifications.internal.domain.PushRules} accepted
	 */
	static ECKey.Builder read(String base64) {
		byte[] point = Base64.getUrlDecoder().decode(base64);
		return new ECKey.Builder(Curve.P_256, Base64URL.encode(Arrays.copyOfRange(point, 1, 1 + COORDINATE_BYTES)),
				Base64URL.encode(Arrays.copyOfRange(point, 1 + COORDINATE_BYTES, BYTES)));
	}

	static byte[] write(ECKey key) {
		return ByteBuffer.allocate(BYTES).put((byte) 4).put(key.getX().decode()).put(key.getY().decode()).array();
	}

}
