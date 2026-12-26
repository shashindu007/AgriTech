package lk.agritech.connect.guidance.internal.web;

import java.util.Arrays;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lk.agritech.connect.guidance.internal.domain.AudienceRole;
import lk.agritech.connect.guidance.internal.service.AnnouncementService;
import lk.agritech.connect.guidance.internal.web.dto.AnnouncementResponse;
import lk.agritech.connect.shared.security.AccessTokenIssuer;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The announcements for the signed-in user (ATC-095). */
@RestController
@RequestMapping("/api/guidance/announcements")
@Tag(name = "guidance")
class AnnouncementController {

	private final AnnouncementService service;

	AnnouncementController(AnnouncementService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize("isAuthenticated()")
	@Operation(summary = "The announcements that are for me now, the newest first",
			description = "The server chooses them from my roles and the district in my profile.")
	List<AnnouncementResponse> mine(@AuthenticationPrincipal Jwt user) {
		// Somebody who waits for approval has no role yet
		List<String> roles = user.getClaimAsStringList(AccessTokenIssuer.ROLES_CLAIM);
		List<AudienceRole> mine = Arrays.stream(AudienceRole.values())
			.filter((role) -> roles != null && roles.contains(role.name()))
			.toList();
		return this.service.shownTo(Long.parseLong(user.getSubject()), mine);
	}

}
