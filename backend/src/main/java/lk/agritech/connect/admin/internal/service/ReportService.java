package lk.agritech.connect.admin.internal.service;

import java.util.List;

import lk.agritech.connect.admin.internal.domain.ReportReason;
import lk.agritech.connect.admin.internal.domain.ReportSubject;
import lk.agritech.connect.admin.internal.domain.ReportTarget;
import lk.agritech.connect.admin.internal.repository.ReportQueries;
import lk.agritech.connect.admin.internal.repository.ReportQueries.NewReport;
import lk.agritech.connect.admin.internal.web.dto.CreateReportRequest;
import lk.agritech.connect.admin.internal.web.dto.ReportReceivedResponse;
import lk.agritech.connect.marketplace.MarketplaceApi;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reports about suspicious listings and sellers (ATC-062). */
@Service
public class ReportService {

	private final ReportQueries reports;

	private final MarketplaceApi marketplace;

	ReportService(ReportQueries reports, MarketplaceApi marketplace) {
		this.reports = reports;
		this.marketplace = marketplace;
	}

	/**
	 * Saves a report for the administrators. A report about the seller also keeps the
	 * listing. A user may report the same seller again from another listing: refusing it
	 * would show that both listings have the same seller.
	 * @throws InvalidInputException when the reason OTHER has no details (400)
	 * @throws NotFoundException when the listing is not active (404)
	 * @throws ConflictException when it is the user's own listing (409)
	 * @throws ApiException when the user already has an open report about it (409)
	 */
	@Transactional
	public ReportReceivedResponse create(long reporterId, CreateReportRequest request) {
		if (request.reason() == ReportReason.OTHER && request.details() == null) {
			throw new InvalidInputException(List.of(new InvalidField("details", "Write what is wrong.")));
		}
		long seller = this.marketplace.findSellerOfActiveListing(request.listingId())
			.orElseThrow(() -> new NotFoundException("Listing"));
		if (seller == reporterId) {
			throw new ConflictException("This is your own listing, so you cannot report it.");
		}
		boolean aboutSeller = request.subject() == ReportSubject.SELLER;
		NewReport report = aboutSeller
				? new NewReport(reporterId, ReportTarget.USER, seller, request.listingId(), request.reason(),
						request.details())
				: new NewReport(reporterId, ReportTarget.LISTING, request.listingId(), null, request.reason(),
						request.details());
		return this.reports.insert(report)
			.map(ReportReceivedResponse::new)
			.orElseThrow(() -> new ApiException(ErrorCode.REPORT_EXISTS,
					"You already reported this. An administrator will review your report."));
	}

}
