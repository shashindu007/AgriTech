package lk.agritech.connect.admin.internal.service;

import java.util.List;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.accounts.VerificationRequest;
import lk.agritech.connect.admin.internal.domain.VerificationGroup;
import lk.agritech.connect.admin.internal.domain.VerificationQueue;
import lk.agritech.connect.admin.internal.web.dto.VerificationCountsResponse;
import lk.agritech.connect.admin.internal.web.dto.VerificationItemResponse;
import lk.agritech.connect.admin.internal.web.dto.VerificationPageResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The verification screens of administrators (ATC-090, ATC-091). The accounts module
 * keeps the requests, decides them and writes the audit history.
 */
@Service
public class VerificationQueueService {

	/** Requests on one page. Each can have photos, so it is a short page. */
	public static final int PAGE_SIZE = 10;

	private final AccountsApi accounts;

	VerificationQueueService(AccountsApi accounts) {
		this.accounts = accounts;
	}

	/**
	 * Waiting requests come with the longest waiting first, approved ones with the newest
	 * first.
	 * @param page from 0
	 */
	@Transactional(readOnly = true)
	public VerificationPageResponse find(VerificationGroup group, VerificationQueue queue, int page, long adminId) {
		boolean waiting = queue == VerificationQueue.PENDING;
		long offset = (long) page * PAGE_SIZE;
		long total = waiting ? this.accounts.countOpenVerifications(group.roles())
				: this.accounts.countApprovedVerifications(group.roles());
		List<VerificationRequest> requests = waiting
				? this.accounts.findOpenVerifications(group.roles(), PAGE_SIZE, offset)
				: this.accounts.findApprovedVerifications(group.roles(), PAGE_SIZE, offset);
		return new VerificationPageResponse(requests.stream().map((request) -> toItem(request, adminId)).toList(), page,
				PAGE_SIZE, total, (int) ((total + PAGE_SIZE - 1) / PAGE_SIZE));
	}

	@Transactional(readOnly = true)
	public VerificationCountsResponse countWaiting() {
		return new VerificationCountsResponse(
				this.accounts.countOpenVerifications(VerificationGroup.DEALER_OFFICER.roles()),
				this.accounts.countOpenVerifications(VerificationGroup.FARMER.roles()),
				this.accounts.countOpenVerifications(VerificationGroup.BUYER.roles()));
	}

	private static VerificationItemResponse toItem(VerificationRequest request, long adminId) {
		return new VerificationItemResponse(request.id(), request.role(), request.fullName(), request.email(),
				request.phone(), request.requestedAt(), request.businessName(), request.registrationNumber(),
				request.officerNumber(), request.districtId(), request.serviceArea(), request.village(),
				request.farmingSince(), request.fileIds(), request.userId() == adminId);
	}

}
