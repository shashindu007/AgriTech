package lk.agritech.connect.accounts.internal.service;

import java.util.Locale;

import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.web.dto.UserResponse;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The language of a user (ATC-005). It is saved on the account, so the website opens in
 * it on every phone after signing in, and emails use it too (ATC-003). The website has no
 * Tamil text yet: a Tamil user sees English with a label until it is ready.
 */
@Service
public class LanguageService {

	private final UserQueries users;

	LanguageService(UserQueries users) {
		this.users = users;
	}

	/**
	 * @param language SI, EN or TA in any case
	 * @return the user with the new language
	 * @throws ApiException 401 when the account was blocked in the meantime
	 */
	@Transactional
	public UserResponse save(long userId, String language) {
		this.users.setLanguage(userId, language.toUpperCase(Locale.ROOT));
		return this.users.findById(userId)
			.filter(UserQueries.UserRow::active)
			.map((user) -> UserResponse.of(user, this.users.roles(userId)))
			.orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, SessionService.SESSION_OVER));
	}

}
