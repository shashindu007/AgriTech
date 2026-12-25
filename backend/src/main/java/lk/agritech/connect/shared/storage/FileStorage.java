package lk.agritech.connect.shared.storage;

import java.time.Instant;

/** Where the content of files is kept. Nothing in it has a public address. */
interface FileStorage {

	void store(String key, String contentType, byte[] content);

	/** Also fine when there is no such file. */
	void delete(String key);

	/**
	 * An address that shows this one file, without signing in, until the given time.
	 */
	String link(String key, Instant expiresAt);

}
