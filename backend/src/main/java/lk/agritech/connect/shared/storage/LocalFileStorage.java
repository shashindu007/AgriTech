package lk.agritech.connect.shared.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Keeps files in a folder: for laptops and tests, so nobody needs an R2 key to work on
 * the project. Links go to {@link LocalFileController} and are signed the same way as R2
 * links: they work for one file and a short time. The signing key is new at every start.
 */
class LocalFileStorage implements FileStorage {

	static final String CONTENT_PATH = "/api/shared/files/content/";

	private static final String HMAC = "HmacSHA256";

	/** Only names that we made ourselves, so a link can never leave the folder. */
	private static final Pattern KEY = Pattern.compile("[0-9a-f-]{36}\\.jpg");

	private final Path directory;

	private final SecretKeySpec signingKey;

	LocalFileStorage(Path directory) {
		this.directory = directory;
		byte[] secret = new byte[32];
		new SecureRandom().nextBytes(secret);
		this.signingKey = new SecretKeySpec(secret, HMAC);
	}

	@Override
	public void store(String key, String contentType, byte[] content) {
		try {
			Files.createDirectories(this.directory);
			Files.write(this.directory.resolve(key), content);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	@Override
	public void delete(String key) {
		try {
			Files.deleteIfExists(this.directory.resolve(key));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	@Override
	public String link(String key, Instant expiresAt) {
		long expires = expiresAt.getEpochSecond();
		return CONTENT_PATH + key + "?expires=" + expires + "&signature=" + sign(key, expires);
	}

	/** The content for a link, or empty when the link is not ours or is too old. */
	Optional<byte[]> read(String key, long expires, String signature) {
		boolean valid = KEY.matcher(key).matches() && Instant.now().getEpochSecond() < expires && MessageDigest
			.isEqual(sign(key, expires).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
		Path file = valid ? this.directory.resolve(key) : null;
		if (file == null || !Files.exists(file)) {
			return Optional.empty();
		}
		try {
			return Optional.of(Files.readAllBytes(file));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private String sign(String key, long expires) {
		try {
			Mac mac = Mac.getInstance(HMAC);
			mac.init(this.signingKey);
			return HexFormat.of().formatHex(mac.doFinal((key + "\n" + expires).getBytes(StandardCharsets.UTF_8)));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Every Java has " + HMAC, ex);
		}
	}

}
