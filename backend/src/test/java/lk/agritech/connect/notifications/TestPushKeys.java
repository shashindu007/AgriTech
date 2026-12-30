package lk.agritech.connect.notifications;

import java.util.Arrays;
import java.util.Base64;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;

/** New keys for each test run (ATC-088), so no key is in the code. */
public record TestPushKeys(String publicKey, String privateKey) {

	public static TestPushKeys make() {
		try {
			ECKey pair = new ECKeyGenerator(Curve.P_256).generate();
			byte[] point = new byte[65];
			point[0] = 4;
			System.arraycopy(pair.getX().decode(), 0, point, 1, 32);
			System.arraycopy(pair.getY().decode(), 0, point, 33, 32);
			return new TestPushKeys(base64(point), pair.getD().toString());
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** 65 bytes that look like a key, but are not on the curve. */
	public static String notOnTheCurve() {
		byte[] point = new byte[65];
		Arrays.fill(point, (byte) 7);
		point[0] = 4;
		return base64(point);
	}

	public static String base64(byte[] bytes) {
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

}
