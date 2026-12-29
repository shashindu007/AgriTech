package lk.agritech.connect.admin.internal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lk.agritech.connect.accounts.AccountModerationApi;
import lk.agritech.connect.accounts.UserAccount;
import lk.agritech.connect.admin.internal.domain.ReportTarget;
import lk.agritech.connect.admin.internal.repository.ModerationQueries;
import lk.agritech.connect.admin.internal.repository.ModerationQueries.ActionRow;
import lk.agritech.connect.admin.internal.repository.ModerationQueries.CaseRow;
import lk.agritech.connect.admin.internal.repository.ModerationQueries.ReportRow;
import lk.agritech.connect.admin.internal.repository.ModerationQueries.SuspensionRow;
import lk.agritech.connect.admin.internal.web.dto.CaseListingResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationActionPageResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationActionResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationCountsResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationListingPageResponse;
import lk.agritech.connect.admin.internal.web.dto.ModerationListingResponse;
import lk.agritech.connect.admin.internal.web.dto.ReportCasePageResponse;
import lk.agritech.connect.admin.internal.web.dto.ReportCaseResponse;
import lk.agritech.connect.admin.internal.web.dto.ReportEntryResponse;
import lk.agritech.connect.admin.internal.web.dto.ReportedListingResponse;
import lk.agritech.connect.admin.internal.web.dto.ReportedUserResponse;
import lk.agritech.connect.admin.internal.web.dto.SuspendedUserPageResponse;
import lk.agritech.connect.admin.internal.web.dto.SuspendedUserResponse;
import lk.agritech.connect.marketplace.ListingModerationApi;
import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.marketplace.ModeratedStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What administrators see on the reports page (ATC-092): the open cases, the decisions
 * and the suspended accounts; and on the listings page (ATC-093).
 * {@link ModerationService} makes the changes.
 */
@Service
public class ModerationQueueService {

	/** A case shows a lot, so it is a short page. */
	public static final int PAGE_SIZE = 10;

	static final int REPORTS_SHOWN = 20;

	private final ModerationQueries moderation;

	private final AccountModerationApi accounts;

	private final ListingModerationApi listings;

	ModerationQueueService(ModerationQueries moderation, AccountModerationApi accounts, ListingModerationApi listings) {
		this.moderation = moderation;
		this.accounts = accounts;
		this.listings = listings;
	}

	@Transactional(readOnly = true)
	public ModerationCountsResponse count() {
		return new ModerationCountsResponse(this.moderation.countCases());
	}

	/**
	 * The open cases, the longest waiting first.
	 * @param page from 0
	 */
	@Transactional(readOnly = true)
	public ReportCasePageResponse findCases(int page, long adminId) {
		long total = this.moderation.countCases();
		Map<CaseRow, List<ReportRow>> reports = new HashMap<>();
		List<CaseRow> cases = this.moderation.findCases(PAGE_SIZE, offset(page));
		cases.forEach((each) -> reports.put(each,
				this.moderation.findOpenReports(each.targetType(), each.targetId(), REPORTS_SHOWN)));
		List<ReportRow> all = reports.values().stream().flatMap(List::stream).toList();

		Map<Long, ModeratedListing> found = this.listings.findListings(ids(all.stream().map(ReportRow::aboutListing)));
		Map<Long, UserAccount> users = this.accounts.findAccounts(ids(Stream.of(all.stream().map(ReportRow::reporterId),
				all.stream().filter((report) -> report.targetType() == ReportTarget.USER).map(ReportRow::targetId),
				found.values().stream().map(ModeratedListing::sellerId))
			.flatMap((stream) -> stream)));

		List<ReportCaseResponse> items = cases.stream()
			// Handled by someone else since the list was read
			.filter((each) -> !reports.get(each).isEmpty())
			.map((each) -> toCase(each, reports.get(each), found, users, adminId))
			.toList();
		return new ReportCasePageResponse(items, page, PAGE_SIZE, total, pages(total));
	}

	/** What was decided, the newest first. */
	@Transactional(readOnly = true)
	public ModerationActionPageResponse findActions(int page) {
		long total = this.moderation.countActions();
		List<ActionRow> actions = this.moderation.findActions(PAGE_SIZE, offset(page));
		Map<Long, ModeratedListing> found = this.listings.findListings(ids(actions.stream()
			.filter((action) -> action.targetType() == ReportTarget.LISTING)
			.map(ActionRow::targetId)));
		Map<Long, UserAccount> users = this.accounts.findAccounts(ids(Stream
			.of(actions.stream().map(ActionRow::adminId),
					actions.stream()
						.filter((action) -> action.targetType() == ReportTarget.USER)
						.map(ActionRow::targetId),
					found.values().stream().map(ModeratedListing::sellerId))
			.flatMap((stream) -> stream)));
		return new ModerationActionPageResponse(
				actions.stream().map((action) -> toAction(action, found, users)).toList(), page, PAGE_SIZE, total,
				pages(total));
	}

	/** The suspended accounts, the newest first. */
	@Transactional(readOnly = true)
	public SuspendedUserPageResponse findSuspended(int page) {
		long total = this.accounts.countSuspended();
		List<UserAccount> users = this.accounts.findSuspended(PAGE_SIZE, offset(page));
		Map<Long, SuspensionRow> reasons = users.isEmpty() ? Map.of()
				: this.moderation.findLastSuspensions(users.stream().map(UserAccount::id).toList());
		return new SuspendedUserPageResponse(users.stream().map((user) -> {
			SuspensionRow last = reasons.get(user.id());
			return new SuspendedUserResponse(toUser(user), (last != null) ? last.reason() : null,
					(last != null) ? last.suspendedAt() : null);
		}).toList(), page, PAGE_SIZE, total, pages(total));
	}

	/**
	 * Listings of all farmers in a status, the newest first (ATC-093).
	 * @param text words from a crop or variety name; may be null
	 */
	@Transactional(readOnly = true)
	public ModerationListingPageResponse findListings(ModeratedStatus status, String text, int page, long adminId) {
		long total = this.listings.countListings(status, text);
		List<ModeratedListing> found = this.listings.searchListings(status, text, PAGE_SIZE, offset(page));
		Map<Long, UserAccount> users = this.accounts.findAccounts(ids(found.stream().map(ModeratedListing::sellerId)));
		return new ModerationListingPageResponse(found.stream().map((listing) -> {
			UserAccount seller = users.get(listing.sellerId());
			boolean own = listing.sellerId() == adminId;
			return new ModerationListingResponse(toListing(listing), (seller != null) ? toUser(seller) : null, own,
					!own && listing.canBeHidden(), !own && listing.canBeRemoved(), !own && listing.isHidden());
		}).toList(), page, PAGE_SIZE, total, pages(total));
	}

	private ReportCaseResponse toCase(CaseRow row, List<ReportRow> reports, Map<Long, ModeratedListing> listings,
			Map<Long, UserAccount> users, long adminId) {
		ReportRow newest = reports.getFirst();
		ModeratedListing listing = find(listings, newest.aboutListing());
		UserAccount user = find(users, reportedUser(row, listing));
		List<ReportEntryResponse> entries = reports.stream()
			.map((report) -> new ReportEntryResponse(report.id(), report.reason(), report.details(),
					nameOf(users, report.reporterId()), report.createdAt(), report.aboutListing()))
			.toList();
		boolean own = user != null && user.id() == adminId;
		List<CaseListingResponse> named = reports.stream()
			.map(ReportRow::aboutListing)
			.distinct()
			.map((id) -> find(listings, id))
			.filter(Objects::nonNull)
			.map((each) -> new CaseListingResponse(toListing(each), !own && each.canBeHidden(),
					!own && each.canBeRemoved(), !own && each.isTakenDown()))
			.toList();
		return new ReportCaseResponse(newest.id(), row.targetType(), row.firstReportedAt(), row.reportCount(), entries,
				(user != null) ? toUser(user) : null, named, own,
				!own && user != null && !user.suspended() && !user.roles().contains("ADMIN"));
	}

	private static Long reportedUser(CaseRow row, ModeratedListing listing) {
		if (row.targetType() == ReportTarget.USER) {
			return row.targetId();
		}
		return (listing != null) ? listing.sellerId() : null;
	}

	private static ModerationActionResponse toAction(ActionRow action, Map<Long, ModeratedListing> listings,
			Map<Long, UserAccount> users) {
		boolean aboutListing = action.targetType() == ReportTarget.LISTING;
		ModeratedListing listing = aboutListing ? listings.get(action.targetId()) : null;
		Long userId = aboutListing ? ((listing != null) ? listing.sellerId() : null) : Long.valueOf(action.targetId());
		return new ModerationActionResponse(action.id(), action.action(), action.targetType(),
				nameOf(users, action.adminId()), action.reason(), action.createdAt(), action.reportCount(),
				nameOf(users, userId), toListing(listing), listing != null && listing.isHidden());
	}

	private ReportedUserResponse toUser(UserAccount user) {
		return new ReportedUserResponse(user.id(), user.fullName(), user.email(), user.roles(), user.suspended(),
				this.moderation.countWarnings(user.id()), this.listings.countOpenOrders(user.id()));
	}

	private static ReportedListingResponse toListing(ModeratedListing listing) {
		return (listing != null) ? new ReportedListingResponse(listing.id(), listing.crop(), listing.variety(),
				listing.district(), listing.quantityAvailable(), listing.unit(), listing.askingPricePerUnit(),
				listing.status(), listing.photoIds()) : null;
	}

	private static String nameOf(Map<Long, UserAccount> users, Long id) {
		UserAccount user = find(users, id);
		return (user != null) ? user.fullName() : null;
	}

	/** Map.of() does not allow a null key. */
	private static <T> T find(Map<Long, T> values, Long id) {
		return (id != null) ? values.get(id) : null;
	}

	private static Set<Long> ids(Stream<Long> values) {
		return values.filter(Objects::nonNull).collect(Collectors.toSet());
	}

	private static long offset(int page) {
		return (long) page * PAGE_SIZE;
	}

	private static int pages(long total) {
		return (int) ((total + PAGE_SIZE - 1) / PAGE_SIZE);
	}

}
