package lk.agritech.connect.shared.security;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Refuses the access token of a blocked account at once (ATC-092). Without this check a
 * suspended user could go on for up to 15 minutes, until the token expires. It costs one
 * lookup by primary key for each request with a token.
 */
class BlockedAccountValidator implements OAuth2TokenValidator<Jwt> {

	private static final OAuth2Error BLOCKED = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
			"This account is blocked.", null);

	/** Empty only in a test of one module, which starts without the accounts module. */
	private final ObjectProvider<BlockedAccounts> accounts;

	BlockedAccountValidator(ObjectProvider<BlockedAccounts> accounts) {
		this.accounts = accounts;
	}

	@Override
	public OAuth2TokenValidatorResult validate(Jwt token) {
		BlockedAccounts blocked = this.accounts.getIfAvailable();
		// The subject of our access tokens is the user ID (AccessTokenIssuer)
		return (blocked != null && blocked.isBlocked(Long.parseLong(token.getSubject())))
				? OAuth2TokenValidatorResult.failure(BLOCKED) : OAuth2TokenValidatorResult.success();
	}

}
