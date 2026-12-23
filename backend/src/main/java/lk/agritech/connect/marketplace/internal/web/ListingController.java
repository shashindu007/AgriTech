package lk.agritech.connect.marketplace.internal.web;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lk.agritech.connect.marketplace.internal.service.ListingService;
import lk.agritech.connect.marketplace.internal.web.dto.ChangeListingStatusRequest;
import lk.agritech.connect.marketplace.internal.web.dto.CreateListingRequest;
import lk.agritech.connect.marketplace.internal.web.dto.ListingResponse;
import lk.agritech.connect.marketplace.internal.web.dto.ListingSourcesResponse;
import lk.agritech.connect.marketplace.internal.web.dto.UpdateListingRequest;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * A farmer's own produce listings (ATC-054, ATC-056). Only farmers may call it. Buyers
 * use {@link ListingSearchController}.
 */
@RestController
@RequestMapping("/api/marketplace/listings")
@Tag(name = "marketplace")
@PreAuthorize("hasRole('FARMER')")
class ListingController {

	private final ListingService service;

	ListingController(ListingService service) {
		this.service = service;
	}

	@GetMapping("/mine")
	@Operation(summary = "My listings", description = "In every status, the newest first.")
	List<ListingResponse> listMine(@AuthenticationPrincipal Jwt user) {
		return this.service.listMine(userId(user));
	}

	@GetMapping("/sources")
	@Operation(summary = "What I can make a listing from",
			description = "My recorded harvests with something left to list, and my active crops for planned produce.")
	ListingSourcesResponse sources(@AuthenticationPrincipal Jwt user) {
		return this.service.sources(userId(user));
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Create a draft listing",
			description = "HARVESTED needs harvestId; PLANNED needs cropCycleId, unitId and readyDate. 404 when the "
					+ "harvest or active crop is not mine; 409 when less than this quantity of the harvest is left.")
	ListingResponse create(@Valid @RequestBody CreateListingRequest request, @AuthenticationPrincipal Jwt user) {
		return this.service.create(userId(user), request);
	}

	@PutMapping("/{id}")
	@Operation(summary = "Change a listing",
			description = "The quantity, and for planned produce the ready date. 404 when it is not mine; 409 when it "
					+ "is closed or sold out, was changed in the meantime, or too little of the harvest is left.")
	ListingResponse update(@PathVariable long id, @Valid @RequestBody UpdateListingRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.update(id, userId(user), request);
	}

	@PostMapping("/{id}/status")
	@Operation(summary = "Publish, pause or close a listing",
			description = "Closing is final and gives what is not sold back to the harvest. 404 when it is not mine; "
					+ "409 when the listing cannot move to this status or was changed in the meantime.")
	ListingResponse changeStatus(@PathVariable long id, @Valid @RequestBody ChangeListingStatusRequest request,
			@AuthenticationPrincipal Jwt user) {
		return this.service.changeStatus(id, userId(user), request);
	}

	/** The subject of our access tokens is the user ID (AccessTokenIssuer). */
	private static long userId(Jwt user) {
		return Long.parseLong(user.getSubject());
	}

}
