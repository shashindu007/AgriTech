package lk.agritech.connect.shared.storage;

import java.time.Instant;

/**
 * A link to one file that works without signing in, but only for a few minutes. Never
 * save or log it; ask for a new one each time.
 *
 * @param url the address of the file, for example for an {@code <img>}
 * @param expiresAt when the link stops working
 */
public record FileLink(String url, Instant expiresAt) {

}
