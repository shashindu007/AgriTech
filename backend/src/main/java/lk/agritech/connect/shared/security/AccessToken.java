package lk.agritech.connect.shared.security;

import java.time.Instant;

/**
 * A signed access token and the moment it stops working.
 *
 * @param value the JWT, sent by the website as {@code Authorization: Bearer <value>}
 * @param expiresAt when the token expires
 */
public record AccessToken(String value, Instant expiresAt) {

	/** Never print the token itself, for example in a log line. */
	@Override
	public String toString() {
		return "AccessToken[value=****, expiresAt=" + this.expiresAt + "]";
	}

}
