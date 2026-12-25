package lk.agritech.connect.accounts.internal.web.dto;

import java.time.Instant;

/**
 * The answer to sign-in and refresh (ATC-002). The refresh token is not here: it travels
 * only in an HttpOnly cookie, which scripts cannot read.
 *
 * @param accessToken sent as {@code Authorization: Bearer}; keep it in memory only
 * @param expiresAt when the access token stops working
 * @param user who is signed in
 */
public record SignedInResponse(String accessToken, Instant expiresAt, UserResponse user) {

	/** Never print the token itself, for example in a log line. */
	@Override
	public String toString() {
		return "SignedInResponse[accessToken=****, expiresAt=" + this.expiresAt + "]";
	}

}
