package lk.agritech.connect.accounts.internal.web.dto;

import java.util.List;

import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;

/**
 * The signed-in user, shown only to that user (ATC-002).
 *
 * @param id the user ID
 * @param fullName the name as saved
 * @param email the email address used to sign in
 * @param preferredLanguage {@code SI}, {@code TA} or {@code EN}
 * @param roles role names, for example {@code ["FARMER"]}. The website uses them to
 * choose the menus; the server checks every request itself.
 */
public record UserResponse(long id, String fullName, String email, String preferredLanguage, List<String> roles) {

	public static UserResponse of(UserRow user, List<String> roles) {
		return new UserResponse(user.id(), user.fullName(), user.email(), user.preferredLanguage(), roles);
	}

}
