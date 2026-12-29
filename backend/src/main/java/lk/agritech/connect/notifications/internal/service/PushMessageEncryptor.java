package lk.agritech.connect.notifications.internal.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.KDF;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.HKDFParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries.Browser;

/**
 * Encrypts a push message so that only one browser can read it, not the push service in
 * between (ATC-088). It follows RFC 8291, with the format {@code aes128gcm} of RFC 8188.
 */
final class PushMessageEncryptor {

	/** What every push service has to take is 4096 bytes in all (RFC 8030). */
	static final int MOST_BYTES = 3993;

	private static final int SALT_BYTES = 16;

	private static final int RECORD_SIZE = 4096;

	private static final int TAG_BITS = 128;

	/** After the text: this is the last part. */
	private static final byte LAST_RECORD = 2;

	private static final SecureRandom RANDOM = new SecureRandom();

	private PushMessageEncryptor() {
	}

	static byte[] encrypt(byte[] text, Browser browser) throws GeneralSecurityException {
		byte[] salt = new byte[SALT_BYTES];
		RANDOM.nextBytes(salt);
		return encrypt(text, browser, salt, newPair());
	}

	/**
	 * @param salt random for each message
	 * @param ours a key pair only for this message, not the one of the server
	 */
	static byte[] encrypt(byte[] text, Browser browser, byte[] salt, ECKey ours) throws GeneralSecurityException {
		if (text.length > MOST_BYTES) {
			throw new IllegalArgumentException("A push message has at most " + MOST_BYTES + " bytes");
		}
		ECKey theirs = PushKeys.read(browser.p256dh()).build();
		byte[] ourPoint = PushKeys.write(ours);

		KDF hkdf = KDF.getInstance("HKDF-SHA256");
		byte[] context = join(ascii("WebPush: info\0"), PushKeys.write(theirs), ourPoint);
		byte[] secret = hkdf.deriveData(HKDFParameterSpec.ofExtract()
			.addIKM(sharedSecret(ours, theirs))
			.addSalt(Base64.getUrlDecoder().decode(browser.auth()))
			.thenExpand(context, 32));
		byte[] forMessage = hkdf.deriveData(HKDFParameterSpec.ofExtract().addIKM(secret).addSalt(salt).extractOnly());
		byte[] key = expand(hkdf, forMessage, "Content-Encoding: aes128gcm\0", 16);
		byte[] nonce = expand(hkdf, forMessage, "Content-Encoding: nonce\0", 12);

		Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
		cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, nonce));
		byte[] encrypted = cipher.doFinal(join(text, new byte[] { LAST_RECORD }));

		byte[] sizes = ByteBuffer.allocate(Integer.BYTES + 1).putInt(RECORD_SIZE).put((byte) PushKeys.BYTES).array();
		return join(salt, sizes, ourPoint, encrypted);
	}

	private static byte[] expand(KDF hkdf, byte[] key, String info, int length) throws GeneralSecurityException {
		return hkdf.deriveData(HKDFParameterSpec.expandOnly(new SecretKeySpec(key, "Generic"), ascii(info), length));
	}

	private static byte[] sharedSecret(ECKey ours, ECKey theirs) throws GeneralSecurityException {
		try {
			KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
			agreement.init(ours.toECPrivateKey());
			agreement.doPhase(theirs.toECPublicKey(), true);
			return agreement.generateSecret();
		}
		catch (JOSEException ex) {
			throw new GeneralSecurityException(ex);
		}
	}

	private static ECKey newPair() throws GeneralSecurityException {
		try {
			return new ECKeyGenerator(Curve.P_256).generate();
		}
		catch (JOSEException ex) {
			throw new GeneralSecurityException(ex);
		}
	}

	private static byte[] ascii(String text) {
		return text.getBytes(StandardCharsets.US_ASCII);
	}

	private static byte[] join(byte[]... parts) {
		ByteBuffer all = ByteBuffer.allocate(Arrays.stream(parts).mapToInt((part) -> part.length).sum());
		for (byte[] part : parts) {
			all.put(part);
		}
		return all.array();
	}

}
