package lk.agritech.connect.admin.internal.service;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import lk.agritech.connect.accounts.AccountModerationApi;
import lk.agritech.connect.admin.internal.domain.ModerationAction;
import lk.agritech.connect.admin.internal.domain.ReportDecision;
import lk.agritech.connect.admin.internal.domain.ReportTarget;
import lk.agritech.connect.admin.internal.repository.ModerationQueries;
import lk.agritech.connect.admin.internal.repository.ModerationQueries.ReportRow;
import lk.agritech.connect.marketplace.ListingModerationApi;
import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators act on reports (ATC-092), and on listings without a report (ATC-093).
 * One decision answers a whole case: every open report about the same listing or user
 * that the administrator could see. Only a decision about one listing of a seller leaves
 * the reports from other listings open. The change, the record of the decision, the audit
 * history and the notifications are saved together or not at all.
 */
@Service
public class ModerationService {

	static final String HANDLED = "This report was handled already.";

	static final String OWN_CASE = "This report is about you. Another administrator has to decide it.";

	static final String NO_LISTING = "There is no listing in this report, so nothing can be hidden or removed.";

	static final String NOT_TAKEN_DOWN = "This listing is not hidden or removed, so its reports still need a decision.";

	static final String OWN_LISTING = "This is your own listing. Another administrator has to decide it.";

	private final ModerationQueries moderation;

	private final AccountModerationApi accounts;

	private final ListingModerationApi listings;

	private final ModerationAuditTrail audit;

	private final ModerationNotifier notifier;

	ModerationService(ModerationQueries moderation, AccountModerationApi accounts, ListingModerationApi listings,
			ModerationAuditTrail audit, ModerationNotifier notifier) {
		this.moderation = moderation;
		this.accounts = accounts;
		this.listings = listings;
		this.audit = audit;
		this.notifier = notifier;
	}

	/**
	 * Answers the case of a report.
	 * @param reportId the newest report the administrator saw. A report that came later
	 * stays open
	 * @param listingId which listing the decision is about. May be null when the reports
	 * name only one, and is not used for other decisions
	 * @throws InvalidInputException when the reports name several listings and none was
	 * chosen (400)
	 * @throws NotFoundException when there is no such report (404)
	 * @throws ConflictException when it was handled already, is about this administrator,
	 * or the decision is not possible any more (409)
	 */
	@Transactional
	public void decide(long reportId, ReportDecision decision, Long listingId, String reason, long adminId) {
		ReportRow newest = this.moderation.findReport(reportId).orElseThrow(() -> new NotFoundException("Report"));
		List<ReportRow> reports = this.moderation.lockOpenUpTo(newest);
		// Another administrator may have been faster
		if (reports.stream().noneMatch((report) -> report.id() == reportId)) {
			throw new ConflictException(HANDLED);
		}
		Long about = newest.aboutListing();
		if (decision.isAboutOneListing()) {
			about = chooseListing(reports, listingId);
			reports = reportsAbout(reports, about);
		}
		ModeratedListing listing = findListing(about);
		long userId = reportedUser(newest, listing);
		if (userId == adminId) {
			throw new ConflictException(OWN_CASE);
		}

		String text = reason.strip();
		long actionId = switch (decision) {
			case DISMISS -> dismiss(newest, reports.size(), adminId, text);
			case WARN -> warn(userId, adminId, text);
			case HIDE_LISTING -> hide(listing, adminId, text);
			case REMOVE_LISTING -> remove(listing, adminId, text);
			case ALREADY_HANDLED -> alreadyHandled(listing, reports.size(), adminId, text);
			case SUSPEND_USER -> suspend(userId, adminId, text);
		};
		this.moderation.close(reports.stream().map(ReportRow::id).toList(), decision == ReportDecision.DISMISS, adminId,
				text, actionId);
		reports.stream()
			.map(ReportRow::reporterId)
			.distinct()
			.forEach((reporter) -> this.notifier.reportReviewed(reporter, actionId));
	}

	/**
	 * Hides a listing without a report. Open reports about it stay in the queue, so the
	 * people who sent them still get an answer.
	 * @throws NotFoundException when there is no such listing (404)
	 * @throws ConflictException when it is not on the market, or is the administrator's
	 * own (409)
	 */
	@Transactional
	public void hideListing(long listingId, String reason, long adminId) {
		hide(findOthersListing(listingId, adminId), adminId, reason.strip());
	}

	/**
	 * Removes a listing for good, without a report. Open reports about it stay in the
	 * queue.
	 * @throws NotFoundException when there is no such listing (404)
	 * @throws ConflictException when it is a draft or over already, or is the
	 * administrator's own (409)
	 */
	@Transactional
	public void removeListing(long listingId, String reason, long adminId) {
		remove(findOthersListing(listingId, adminId), adminId, reason.strip());
	}

	/**
	 * Ends the hiding of a listing. It is paused then, and its farmer hears about it.
	 * @throws NotFoundException when there is no such listing (404)
	 * @throws ConflictException when it is not hidden, or is the administrator's own
	 * (409)
	 */
	@Transactional
	public void showAgain(long listingId, String reason, long adminId) {
		ModeratedListing listing = findOthersListing(listingId, adminId);
		String text = reason.strip();
		this.listings.showAgain(listingId, adminId, text);
		long actionId = this.moderation.insertAction(adminId, ModerationAction.RESTORE, ReportTarget.LISTING, listingId,
				text);
		this.notifier.listingShownAgain(listing, actionId);
	}

	/**
	 * Opens a suspended account again. The accounts module sends the email.
	 * @throws NotFoundException when there is no such user (404)
	 * @throws ConflictException when the account is not suspended (409)
	 */
	@Transactional
	public void liftSuspension(long userId, String reason, long adminId) {
		String text = reason.strip();
		this.accounts.liftSuspension(userId, adminId, text);
		this.moderation.insertAction(adminId, ModerationAction.RESTORE, ReportTarget.USER, userId, text);
	}

	private long dismiss(ReportRow report, int count, long adminId, String reason) {
		this.audit.dismissed(report.targetType(), report.targetId(), count, adminId, reason);
		return this.moderation.insertAction(adminId, ModerationAction.DISMISS, report.targetType(), report.targetId(),
				reason);
	}

	private long warn(long userId, long adminId, String reason) {
		this.audit.warned(userId, adminId, reason);
		long actionId = this.moderation.insertAction(adminId, ModerationAction.WARN, ReportTarget.USER, userId, reason);
		this.notifier.warned(userId, reason, actionId);
		return actionId;
	}

	private long hide(ModeratedListing listing, long adminId, String reason) {
		if (listing == null) {
			throw new ConflictException(NO_LISTING);
		}
		this.listings.hide(listing.id(), adminId, reason);
		long actionId = this.moderation.insertAction(adminId, ModerationAction.HIDE, ReportTarget.LISTING, listing.id(),
				reason);
		this.notifier.listingHidden(listing, reason, actionId);
		return actionId;
	}

	private long remove(ModeratedListing listing, long adminId, String reason) {
		if (listing == null) {
			throw new ConflictException(NO_LISTING);
		}
		this.listings.remove(listing.id(), adminId, reason);
		long actionId = this.moderation.insertAction(adminId, ModerationAction.REMOVE, ReportTarget.LISTING,
				listing.id(), reason);
		this.notifier.listingRemoved(listing, reason, actionId);
		return actionId;
	}

	/**
	 * The reports join the decision that hid or removed the listing, so the history shows
	 * no second one.
	 */
	private long alreadyHandled(ModeratedListing listing, int reports, long adminId, String reason) {
		if (listing == null || !listing.isTakenDown()) {
			throw new ConflictException(NOT_TAKEN_DOWN);
		}
		long actionId = this.moderation.findLastTakeDown(listing.id())
			.orElseThrow(() -> new ConflictException(NOT_TAKEN_DOWN));
		this.audit.alreadyHandled(listing.id(), reports, adminId, reason);
		return actionId;
	}

	private long suspend(long userId, long adminId, String reason) {
		this.accounts.suspend(userId, adminId, reason);
		return this.moderation.insertAction(adminId, ModerationAction.SUSPEND_USER, ReportTarget.USER, userId, reason);
	}

	/** Nobody decides about their own listing. */
	private ModeratedListing findOthersListing(long listingId, long adminId) {
		ModeratedListing listing = findListing(listingId);
		if (listing == null) {
			throw new NotFoundException("Listing");
		}
		if (listing.sellerId() == adminId) {
			throw new ConflictException(OWN_LISTING);
		}
		return listing;
	}

	private ModeratedListing findListing(Long listingId) {
		return (listingId != null) ? this.listings.findListings(Set.of(listingId)).get(listingId) : null;
	}

	/** The listing the administrator chose, or the only one there is; null for none. */
	private static Long chooseListing(List<ReportRow> reports, Long chosen) {
		Set<Long> named = reports.stream()
			.map(ReportRow::aboutListing)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		if (chosen == null && named.size() > 1) {
			throw new InvalidInputException(List.of(new InvalidField("listingId", "Choose the listing.")));
		}
		if (chosen != null && !named.contains(chosen)) {
			// Its reports were answered since the administrator opened the page
			throw new ConflictException(HANDLED);
		}
		return (chosen != null) ? chosen : named.stream().findFirst().orElse(null);
	}

	private static List<ReportRow> reportsAbout(List<ReportRow> reports, Long listingId) {
		return reports.stream().filter((report) -> Objects.equals(report.aboutListing(), listingId)).toList();
	}

	/** Reports are only about listings and users so far, and neither is ever deleted. */
	private static long reportedUser(ReportRow report, ModeratedListing listing) {
		if (report.targetType() == ReportTarget.USER) {
			return report.targetId();
		}
		if (listing == null) {
			throw new NotFoundException("Listing");
		}
		return listing.sellerId();
	}

}
