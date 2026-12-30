package lk.agritech.connect.notifications.internal.service;

import java.security.GeneralSecurityException;
import java.security.Signature;
import java.util.Arrays;
import java.util.Base64;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.util.Base64URL;
import lk.agritech.connect.notifications.internal.domain.PushRules;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * Our key pair for push messages ({@code agritech.push.*}, ATC-088, ADR-009). Without
 * keys the app works and push is not available. With wrong keys it does not start: every
 * browser that subscribes with them would be lost.
 *
 * @param publicKey what browsers get, 65 bytes as base64url
 * @param privateKey proves that a message is from us, 32 bytes as base64url; from the
 * password manager, never in Git
 */
@ConfigurationProperties("agritech.push")
public record PushProperties(@DefaultValue("") String publicKey, @DefaultValue("") String privateKey) {

	public PushProperties {
		if ((StringUtils.hasText(publicKey) || StringUtils.hasText(privateKey)) && !isPair(publicKey, privateKey)) {
			throw new IllegalArgumentException("VAPID_PUBLIC_KEY and VAPID_PRIVATE_KEY are not a pair. "
					+ "Make both with infra/docker/make-push-keys.mjs, or leave both empty.");
		}
	}

	boolean configured() {
		return StringUtils.hasText(this.publicKey);
	}

	/** Signs with one key and checks with the other. */
	private static boolean isPair(String publicKey, String privateKey) {
		if (!PushRules.isPublicKey(publicKey)) {
			return false;
		}
		byte[] point = Base64.getUrlDecoder().decode(publicKey);
		try {
			ECKey pair = new ECKey.Builder(Curve.P_256, Base64URL.encode(Arrays.copyOfRange(point, 1, 33)),
					Base64URL.encode(Arrays.copyOfRange(point, 33, point.length)))
				.d(new Base64URL(privateKey))
				.build();
			Signature signature = Signature.getInstance("SHA256withECDSA");
			signature.initSign(pair.toECPrivateKey());
			signature.update(point);
			byte[] signed = signature.sign();
			signature.initVerify(pair.toECPublicKey());
			signature.update(point);
			return signature.verify(signed);
		}
		catch (JOSEException | GeneralSecurityException | RuntimeException ex) {
			return false;
		}
	}

	/** Never prints the private key. */
	@Override
	public String toString() {
		return "PushProperties[publicKey=" + this.publicKey + "]";
	}

}
