package lk.agritech.connect.accounts.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * A refresh token on its way to the browser's cookie. The database keeps only its hash.
 *
 * @param value 256 random bits, safe to put in a cookie
 * @param expiresAt when the token stops working if it is not used
 */
public record RefreshToken(String value, Instant expiresAt) {

	private static final int BYTES = 32;

	private static final SecureRandom RANDOM = new SecureRandom();

	static RefreshToken create(Instant expiresAt) {
		byte[] bytes = new byte[BYTES];
		RANDOM.nextBytes(bytes);
		return new RefreshToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes), expiresAt);
	}

	/**
	 * A fast hash is enough here, unlike for a password: the token is random, so it
	 * cannot be guessed from a list.
	 */
	static String hash(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("Every Java has SHA-256", ex);
		}
	}

	/** Never print the token itself, for example in a log line. */
	@Override
	public String toString() {
		return "RefreshToken[value=****, expiresAt=" + this.expiresAt + "]";
	}

}
