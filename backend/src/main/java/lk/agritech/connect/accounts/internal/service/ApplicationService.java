package lk.agritech.connect.accounts.internal.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.accounts.internal.domain.PhoneNumber;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.domain.VerificationStatus;
import lk.agritech.connect.accounts.internal.repository.ApplicationQueries;
import lk.agritech.connect.accounts.internal.repository.ApplicationQueries.DealerRow;
import lk.agritech.connect.accounts.internal.repository.ApplicationQueries.OfficerRow;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationQueries.RequestRow;
import lk.agritech.connect.accounts.internal.web.dto.ApplicationResponse;
import lk.agritech.connect.accounts.internal.web.dto.DealerDetails;
import lk.agritech.connect.accounts.internal.web.dto.OfficerDetails;
import lk.agritech.connect.accounts.internal.web.dto.SaveDealerApplicationRequest;
import lk.agritech.connect.accounts.internal.web.dto.SaveOfficerApplicationRequest;
import lk.agritech.connect.accounts.internal.web.dto.VerificationResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.storage.FilePurpose;
import lk.agritech.connect.shared.storage.FileService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A dealer or officer waits for approval (ATC-008). Until then the user has no role, so
 * every tool of the role stays locked by the normal role checks. The user can correct the
 * details, add documents and, after a refusal, ask again.
 */
@Service
public class ApplicationService {

	static final String APPROVED = "Your account is approved already, so these details cannot be changed here.";

	private final ApplicationQueries applications;

	private final VerificationQueries verifications;

	private final UserQueries users;

	private final FileService files;

	private final BuyerProfileService buyers;

	ApplicationService(ApplicationQueries applications, VerificationQueries verifications, UserQueries users,
			FileService files, BuyerProfileService buyers) {
		this.applications = applications;
		this.verifications = verifications;
		this.users = users;
		this.files = files;
		this.buyers = buyers;
	}

	/** Saves the details of a new dealer and asks for approval. */
	void openForDealer(long userId, DealerDetails details) {
		this.applications.saveDealer(userId, toRow(details));
		this.verifications.insert(userId, Role.DEALER);
	}

	/** Saves the details of a new officer and asks for approval. */
	void openForOfficer(long userId, OfficerDetails details) {
		this.applications.saveOfficer(userId, toRow(details));
		this.verifications.insert(userId, Role.OFFICER);
	}

	/**
	 * @throws NotFoundException when the user did not sign up as a dealer or officer
	 * (404)
	 */
	@Transactional(readOnly = true)
	public ApplicationResponse get(long userId) {
		RequestRow request = this.verifications.latest(userId, Role.DEALER, Role.OFFICER)
			.orElseThrow(ApplicationService::notFound);
		String fullName = this.users.findById(userId).orElseThrow(ApplicationService::notFound).fullName();
		DealerDetails dealer = null;
		OfficerDetails officer = null;
		if (request.role() == Role.DEALER) {
			dealer = this.applications.findDealer(userId)
				.map((row) -> new DealerDetails(row.businessName(), row.registrationNumber(), row.districtId(),
						row.phone()))
				.orElseThrow(ApplicationService::notFound);
		}
		else {
			officer = this.applications.findOfficer(userId)
				.map((row) -> new OfficerDetails(row.officerNumber(), row.districtId(), row.serviceArea(), row.phone()))
				.orElseThrow(ApplicationService::notFound);
		}
		return new ApplicationResponse(request.role(), fullName, dealer, officer,
				this.verifications.files(request.id()),
				new VerificationResponse(request.status(), request.reason(), request.requestedAt()));
	}

	/**
	 * Saves corrected details and asks for approval with them.
	 * @throws NotFoundException when the user did not sign up as a dealer (404)
	 * @throws ConflictException when the user is approved already (409)
	 * @throws InvalidInputException when the district is not offered or a photo is not
	 * the user's (400)
	 */
	@Transactional
	public ApplicationResponse saveDealer(long userId, SaveDealerApplicationRequest request) {
		int districtBefore = checkCanChange(userId, Role.DEALER).dealer().districtId();
		checkDistrict(districtBefore, request.profile().districtId());
		this.applications.saveDealer(userId, toRow(request.profile()));
		return askAgain(userId, Role.DEALER, request.fullName(), request.fileIds());
	}

	/** The same as {@link #saveDealer} for an officer. */
	@Transactional
	public ApplicationResponse saveOfficer(long userId, SaveOfficerApplicationRequest request) {
		int districtBefore = checkCanChange(userId, Role.OFFICER).officer().districtId();
		checkDistrict(districtBefore, request.profile().districtId());
		this.applications.saveOfficer(userId, toRow(request.profile()));
		return askAgain(userId, Role.OFFICER, request.fullName(), request.fileIds());
	}

	private ApplicationResponse checkCanChange(long userId, Role role) {
		// An administrator who is deciding now goes first
		this.users.lock(userId);
		ApplicationResponse application = get(userId);
		if (application.role() != role) {
			throw notFound();
		}
		if (application.verification().status() == VerificationStatus.APPROVED) {
			throw new ConflictException(APPROVED);
		}
		return application;
	}

	/** A district that is not offered any more can be kept, but not chosen. */
	private void checkDistrict(int before, int chosen) {
		if (before != chosen && !this.users.districtExists(chosen)) {
			throw new InvalidInputException(
					List.of(new InvalidField("profile.districtId", RegistrationService.UNKNOWN_DISTRICT)));
		}
	}

	private ApplicationResponse askAgain(long userId, Role role, String fullName, List<Long> fileIds) {
		Set<Long> uniqueFiles = new LinkedHashSet<>(fileIds);
		this.files.checkOwned(uniqueFiles, userId, FilePurpose.VERIFICATION_DOCUMENT, "fileIds");
		boolean newName = this.users.findById(userId).filter((user) -> user.fullName().equals(fullName)).isEmpty();
		this.users.setFullName(userId, fullName);
		if (newName) {
			// The name belongs to the account, so a buyer badge was given for the old one
			this.buyers.verifiedDetailsChanged(userId);
		}
		this.verifications.deleteOpen(userId, role);
		long requestId = this.verifications.insert(userId, role).orElseThrow(() -> new ConflictException(APPROVED));
		uniqueFiles.forEach((fileId) -> this.verifications.addFile(requestId, fileId));
		return get(userId);
	}

	private static DealerRow toRow(DealerDetails details) {
		return new DealerRow(details.businessName(), details.registrationNumber(), details.districtId(),
				PhoneNumber.normalize(details.phone()));
	}

	private static OfficerRow toRow(OfficerDetails details) {
		return new OfficerRow(details.officerNumber(), details.districtId(), details.serviceArea(),
				PhoneNumber.normalize(details.phone()));
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Application");
	}

}
