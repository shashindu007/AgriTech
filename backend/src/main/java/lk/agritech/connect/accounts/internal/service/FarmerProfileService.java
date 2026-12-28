package lk.agritech.connect.accounts.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.accounts.internal.domain.PhoneNumber;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries.FarmerRow;
import lk.agritech.connect.accounts.internal.repository.FarmerQueries.FarmerValues;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.web.dto.FarmerDetails;
import lk.agritech.connect.accounts.internal.web.dto.FarmerProfileResponse;
import lk.agritech.connect.accounts.internal.web.dto.SaveFarmerProfileRequest;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The signed-in farmer's own profile (ATC-004). Only the farmer reads it here; what
 * others may see is decided by the privacy controls (ATC-006).
 */
@Service
public class FarmerProfileService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final FarmerQueries farmers;

	private final UserQueries users;

	private final BuyerProfileService buyers;

	private final Clock clock;

	@Autowired
	FarmerProfileService(FarmerQueries farmers, UserQueries users, BuyerProfileService buyers) {
		this(farmers, users, buyers, Clock.system(SRI_LANKA));
	}

	FarmerProfileService(FarmerQueries farmers, UserQueries users, BuyerProfileService buyers, Clock clock) {
		this.farmers = farmers;
		this.users = users;
		this.buyers = buyers;
		this.clock = clock;
	}

	/**
	 * @throws NotFoundException when the user has no farmer profile, for example when an
	 * administrator gave the role (404); saving makes one
	 */
	@Transactional(readOnly = true)
	public FarmerProfileResponse get(long userId) {
		FarmerRow farmer = this.farmers.find(userId).orElseThrow(() -> new NotFoundException("Farmer profile"));
		FarmerValues values = farmer.values();
		return new FarmerProfileResponse(farmer.fullName(), new FarmerDetails(values.districtId(), values.village(),
				values.phone(), values.farmingSince(), values.about()));
	}

	/**
	 * Saves the name and the details. A farmer who is also a verified buyer and changes
	 * the name is not a verified buyer any more (ATC-091).
	 * @throws InvalidInputException when the district is not offered or the year is in
	 * the future (400)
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
		boolean renamed = this.users.findById(userId)
			.filter((user) -> !user.fullName().equals(request.fullName()))
			.isPresent();
		this.users.setFullName(userId, request.fullName());
		if (renamed) {
			this.buyers.verifiedDetailsChanged(userId);
		}
		if (before == null) {
			this.farmers.insert(userId, values);
		}
		else {
			this.farmers.update(userId, values);
		}
		return get(userId);
	}

}
