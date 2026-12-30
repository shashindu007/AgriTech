package lk.agritech.connect.accounts.internal.web.dto;

import java.util.Set;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.accounts.internal.domain.Role;

/**
 * All roles a user has from now on (ATC-009). A role that is not in the list is taken
 * away.
 *
 * @param roles at least one role
 */
public record ChangeRolesRequest(@NotEmpty(message = "Choose at least one role.") @Size(max = 5,
		message = "Choose each role once.") Set<@NotNull Role> roles) {

}
