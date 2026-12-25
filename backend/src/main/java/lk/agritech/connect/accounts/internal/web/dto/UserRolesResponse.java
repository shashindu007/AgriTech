package lk.agritech.connect.accounts.internal.web.dto;

import java.util.List;

/**
 * The roles of a user after a change (ATC-009).
 *
 * @param userId the user ID
 * @param roles role names, for example {@code ["FARMER"]}
 */
public record UserRolesResponse(long userId, List<String> roles) {

}
