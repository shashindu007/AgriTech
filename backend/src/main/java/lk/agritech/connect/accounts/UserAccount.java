package lk.agritech.connect.accounts;

import java.util.List;

/**
 * An account for an administrator screen. Never show it to other users.
 *
 * @param email may be null
 * @param roles role names such as {@code FARMER}
 */
public record UserAccount(long id, String fullName, String email, List<String> roles, boolean suspended) {

}
