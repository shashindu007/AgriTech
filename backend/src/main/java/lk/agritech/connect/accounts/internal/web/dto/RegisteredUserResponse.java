package lk.agritech.connect.accounts.internal.web.dto;

import java.util.List;

/**
 * The new account after registration (ATC-001). Never contains the password or its hash.
 *
 * @param id the user ID
 * @param fullName the name as saved
 * @param email the email address in lower case, used to sign in
 * @param preferredLanguage {@code SI}, {@code TA} or {@code EN} (ER diagram)
 * @param roles role names, for example {@code ["FARMER"]}
 */
public record RegisteredUserResponse(long id, String fullName, String email, String preferredLanguage,
		List<String> roles) {

}
