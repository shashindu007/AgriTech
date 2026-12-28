package lk.agritech.connect.accounts.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import lk.agritech.connect.accounts.internal.domain.PhoneNumber;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries.FarmerRow;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries.FarmerValues;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.web.dto.FarmerDetails;
import lk.agritech.connect.accounts.internal.web.dto.FarmerProfileResponse;
import lk.agritech.connect.accounts.internal.web.dto.SaveFarmerProfileRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The signed-in farmer's own profile (ATC-004) and verification (ATC-091). Only the
 * farmer reads it here; what others may see is decided by the privacy controls (ATC-006).
 */
@Service
public class FarmerProfileService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final FarmerQueries farmers;

	private final UserQueries users;

	private final ProfileVerificationService verification;

	private final Clock clock;

	@Autowired
	FarmerProfileService(FarmerQueries farmers, UserQueries users, ProfileVerificationService verification) {
		this(farmers, users, verification, Clock.system(SRI_LANKA));
	}

	FarmerProfileService(FarmerQueries farmers, UserQueries users, ProfileVerificationService verification,
			Clock clock) {
		this.farmers = farmers;
		this.users = users;
		this.verification = verification;
		this.clock = clock;
	}

	/**
	 * @throws NotFoundException when the user has no farmer profile, for example when an
	 * administrator gave the role (404); saving makes one
	 */
	@Transactional(readOnly = true)
	public FarmerProfileResponse get(long userId) {
		FarmerRow farmer = this.farmers.find(userId).orElseThrow(FarmerProfileService::notFound);
		FarmerValues values = farmer.values();
		return new FarmerProfileResponse(farmer.fullName(), new FarmerDetails(values.districtId(), values.village(),
				values.phone(), values.farmingSince(), values.about()), this.verification.status(userId, Role.FARMER));
	}

	/**
	 * Saves the name and the details. An administrator checked the name and the phone
	 * number, so a verified farmer who changes one is not verified any more (ATC-091).
	 * @throws InvalidInputException when the district is not offered or the year is in
	 * the future (400)
	 * @throws ConflictException when the name was approved for a dealer or officer (409)
	 */
	@Transactional
	public FarmerProfileResponse save(long userId, SaveFarmerProfileRequest request) {
		this.users.lock(userId);
		FarmerDetails details = request.profile();
		FarmerRow before = this.farmers.find(userId).orElse(null);

		List<InvalidField> problems = new ArrayList<>();
		boolean keepsDistrict = before != null && before.values().districtId() == details.districtId();
		if (!keepsDistrict && !this.users.districtExists(details.districtId())) {
			problems.add(new InvalidField("profile.districtId", RegistrationService.UNKNOWN_DISTRICT));
		}
		if (details.farmingSince() != null && details.farmingSince() > LocalDate.now(this.clock).getYear()) {
			problems.add(new InvalidField("profile.farmingSince", FarmerDetails.YEAR));
		}
		if (!problems.isEmpty()) {
			throw new InvalidInputException(problems);
		}

		FarmerValues values = new FarmerValues(details.districtId(), details.village(),
				PhoneNumber.normalize(details.phone()), details.farmingSince(), details.about());
		boolean renamed = this.verification.rename(userId, request.fullName());
		if (before == null) {
			this.farmers.insert(userId, values);
		}
		else {
			this.farmers.update(userId, values);
			if (!renamed && !Objects.equals(before.values().phone(), values.phone())) {
				this.verification.checkedDetailsChanged(userId, Role.FARMER);
			}
		}
		return get(userId);
	}

	/**
	 * Asks an administrator to verify the farmer (ATC-091).
	 * @throws NotFoundException when there is no profile to verify (404)
	 * @throws InvalidInputException when the profile has no phone number (400)
	 * @throws ConflictException when a request is open or approved already (409)
	 */
	@Transactional
	public FarmerProfileResponse requestVerification(long userId) {
		this.users.lock(userId);
		FarmerRow farmer = this.farmers.find(userId).orElseThrow(FarmerProfileService::notFound);
		this.verification.ask(userId, Role.FARMER, farmer.values().phone());
		return get(userId);
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Farmer profile");
	}

}
