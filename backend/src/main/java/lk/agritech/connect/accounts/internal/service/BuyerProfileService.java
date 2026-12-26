package lk.agritech.connect.accounts.internal.service;

import java.util.List;
import java.util.Objects;

import lk.agritech.connect.accounts.internal.domain.PhoneNumber;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.BuyerQueries;
import lk.agritech.connect.accounts.internal.repository.BuyerQueries.BuyerRow;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries;
import lk.agritech.connect.accounts.internal.web.dto.BuyerDetails;
import lk.agritech.connect.accounts.internal.web.dto.BuyerProfileResponse;
import lk.agritech.connect.accounts.internal.web.dto.SaveBuyerProfileRequest;
import lk.agritech.connect.accounts.internal.web.dto.VerificationResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The signed-in buyer's own profile and verification (ATC-007). A buyer can use the
 * market at once; being verified is an extra that an administrator gives (ATC-091).
 */
@Service
public class BuyerProfileService {

	static final String ALREADY_ASKED = "You already asked to be verified.";

	private final BuyerQueries buyers;

	private final UserQueries users;

	private final VerificationQueries verifications;

	private final AccountsAuditTrail audit;

	BuyerProfileService(BuyerQueries buyers, UserQueries users, VerificationQueries verifications,
			AccountsAuditTrail audit) {
		this.buyers = buyers;
		this.users = users;
		this.verifications = verifications;
		this.audit = audit;
	}

	/**
	 * @throws NotFoundException when the user has no buyer profile, for example when an
	 * administrator gave the role (404); saving makes one
	 */
	@Transactional(readOnly = true)
	public BuyerProfileResponse get(long userId) {
		BuyerRow buyer = this.buyers.find(userId).orElseThrow(BuyerProfileService::notFound);
		VerificationResponse verification = this.verifications.latest(userId, Role.BUYER)
			.map((request) -> new VerificationResponse(request.status(), request.reason(), request.requestedAt()))
			.orElse(VerificationResponse.NONE);
		return new BuyerProfileResponse(buyer.fullName(),
				new BuyerDetails(buyer.businessName(), buyer.districtId(), buyer.phone()), verification);
	}

	/**
	 * Saves the details. An administrator verified the names and the phone number, so a
	 * verified buyer who changes one of them is not verified any more and has to ask
	 * again.
	 * @throws InvalidInputException when the district is not offered (400)
	 */
	@Transactional
	public BuyerProfileResponse save(long userId, SaveBuyerProfileRequest request) {
		this.users.lock(userId);
		BuyerDetails details = request.profile();
		BuyerRow before = this.buyers.find(userId).orElse(null);
		boolean keepsDistrict = before != null && before.districtId() == details.districtId();
		if (!keepsDistrict && !this.users.districtExists(details.districtId())) {
			throw new InvalidInputException(
					List.of(new InvalidField("profile.districtId", RegistrationService.UNKNOWN_DISTRICT)));
		}

		String phone = PhoneNumber.normalize(details.phone());
		this.users.setFullName(userId, request.fullName());
		if (before == null) {
			this.buyers.insert(userId, details.businessName(), details.districtId(), phone);
		}
		else {
			this.buyers.update(userId, details.businessName(), details.districtId(), phone);
			if (!before.fullName().equals(request.fullName())
					|| !Objects.equals(before.businessName(), details.businessName())
					|| !Objects.equals(before.phone(), phone)) {
				verifiedDetailsChanged(userId);
			}
		}
		return get(userId);
	}

	/**
	 * A name or phone number an administrator checked, or is about to check, has changed:
	 * an approval is taken back and an open request is made new. Also for a buyer who
	 * changes the name on another profile. Call it inside the transaction of the change.
	 */
	void verifiedDetailsChanged(long userId) {
		this.verifications.removeApproval(userId, Role.BUYER, null)
			.ifPresent((requestId) -> this.audit.verificationRemoved(requestId, userId, Role.BUYER, userId));
		// An administrator must see the new details before deciding
		if (this.verifications.deleteOpen(userId, Role.BUYER)) {
			this.verifications.insert(userId, Role.BUYER);
		}
	}

	/**
	 * Asks an administrator to verify the buyer.
	 * @throws NotFoundException when there is no profile to verify (404)
	 * @throws ConflictException when a request is open or approved already (409)
	 */
	@Transactional
	public BuyerProfileResponse requestVerification(long userId) {
		this.users.lock(userId);
		if (this.buyers.find(userId).isEmpty()) {
			throw notFound();
		}
		this.verifications.insert(userId, Role.BUYER).orElseThrow(() -> new ConflictException(ALREADY_ASKED));
		return get(userId);
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Buyer profile");
	}

}
