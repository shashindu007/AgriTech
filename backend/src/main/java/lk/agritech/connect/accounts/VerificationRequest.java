package lk.agritech.connect.accounts;

import java.time.Instant;
import java.util.List;

/**
 * An open verification request with everything an administrator needs to decide. Details
 * that do not belong to the role are null.
 *
 * @param id the request
 * @param userId who asked
 * @param role {@code FARMER}, {@code BUYER}, {@code DEALER} or {@code OFFICER}
 * @param businessName of a buyer (optional) or dealer
 * @param registrationNumber the business registration of a dealer
 * @param officerNumber the officer ID of an officer
 * @param districtId the district of the farm, the business or the service area
 * @param serviceArea a smaller area inside the district, for an officer (optional)
 * @param village of a farmer (optional)
 * @param farmingSince the year a farmer started farming (optional)
 * @param phone starts with {@code +94}, or null
 * @param fileIds photos of documents; an administrator opens them with {@code GET
 * /api/shared/files/{id}}
 */
public record VerificationRequest(long id, long userId, String role, String fullName, String email, Instant requestedAt,
		String businessName, String registrationNumber, String officerNumber, int districtId, String serviceArea,
		String village, Integer farmingSince, String phone, List<Long> fileIds) {

	/** Never print personal data, for example in a log line. */
	@Override
	public String toString() {
		return "VerificationRequest[id=" + this.id + ", userId=" + this.userId + ", role=" + this.role + "]";
	}

}
