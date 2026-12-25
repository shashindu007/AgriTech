package lk.agritech.connect.accounts.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.accounts.internal.service.UserRoleService;
import lk.agritech.connect.accounts.internal.web.dto.ChangeRolesRequest;
import lk.agritech.connect.accounts.internal.web.dto.UserRolesResponse;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What an administrator may change about a user account (ATC-009). */
@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "accounts")
class AdminUserController {

	private final UserRoleService roles;

	AdminUserController(UserRoleService roles) {
		this.roles = roles;
	}

	@PutMapping("/{id}/roles")
	@Operation(summary = "Change the roles of a user",
			description = "The list replaces the old roles, and the user has to sign in again. 409 CONFLICT when "
					+ "this would leave no administrator.")
	UserRolesResponse changeRoles(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
			@Valid @RequestBody ChangeRolesRequest request) {
		return this.roles.changeRoles(Long.parseLong(jwt.getSubject()), id, request.roles());
	}

}
