package lk.agritech.connect.admin.internal.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.accounts.AccountModerationApi;
import lk.agritech.connect.admin.internal.domain.ModerationAction;
import lk.agritech.connect.admin.internal.domain.ReportDecision;
import lk.agritech.connect.admin.internal.domain.ReportReason;
import lk.agritech.connect.admin.internal.domain.ReportTarget;
import lk.agritech.connect.admin.internal.repository.ModerationQueries;
import lk.agritech.connect.admin.internal.repository.ModerationQueries.ReportRow;
import lk.agritech.connect.marketplace.ListingModerationApi;
import lk.agritech.connect.marketplace.ModeratedListing;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.TranslatedNames;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** One decision answers a whole case (ATC-092). Made-up people and produce. */
class ModerationServiceTests {

	private static final long ADMIN = 1;

	private static final long SELLER = 2;

	private static final long LISTING = 30;

	private static final long OTHER_LISTING = 31;

	private static final long ACTION = 90;

	private static final TranslatedNames NAMES = new TranslatedNames("Test Beans", null, null);

	private static final ModeratedListing BEANS = beans("ACTIVE");

	private final ModerationQueries queries = mock();

	private final AccountModerationApi accounts = mock();

	private final ListingModerationApi listings = mock();

	private final ModerationAuditTrail audit = mock();

	private final ModerationNotifier notifier = mock();

	private final ModerationService service = new ModerationService(this.queries, this.accounts, this.listings,
			this.audit, this.notifier);

	@BeforeEach
	void givenAListing() {
		given(this.listings.findListings(Set.of(LISTING))).willReturn(Map.of(LISTING, BEANS));
		given(this.queries.insertAction(anyLong(), any(), any(), anyLong(), anyString())).willReturn(ACTION);
	}

	@Test
	void oneDecisionClosesAllReportsAndTellsEachReporterOnce() {
		givenReports(aboutListing(5, 11), aboutListing(6, 12), aboutListing(7, 11));

		this.service.decide(7, ReportDecision.HIDE_LISTING, null, " Not real ", ADMIN);

		verify(this.listings).hide(LISTING, ADMIN, "Not real");
		verify(this.queries).insertAction(ADMIN, ModerationAction.HIDE, ReportTarget.LISTING, LISTING, "Not real");
		verify(this.queries).close(List.of(5L, 6L, 7L), false, ADMIN, "Not real", ACTION);
		verify(this.notifier).listingHidden(BEANS, "Not real", ACTION);
		verify(this.notifier, times(1)).reportReviewed(11, ACTION);
		verify(this.notifier, times(1)).reportReviewed(12, ACTION);
	}

	@Test
	void aReportedListingCanBeRemoved() {
		givenReports(aboutListing(5, 11));

		this.service.decide(5, ReportDecision.REMOVE_LISTING, null, "Not real", ADMIN);

		verify(this.listings).remove(LISTING, ADMIN, "Not real");
		verify(this.queries).insertAction(ADMIN, ModerationAction.REMOVE, ReportTarget.LISTING, LISTING, "Not real");
		verify(this.queries).close(List.of(5L), false, ADMIN, "Not real", ACTION);
		verify(this.notifier).listingRemoved(BEANS, "Not real", ACTION);
		verify(this.notifier).reportReviewed(11, ACTION);
	}

	@Test
	void aListingIsHiddenOrRemovedWithoutAReport() {
		this.service.hideListing(LISTING, " Wrong crop ", ADMIN);
		this.service.removeListing(LISTING, " Not real ", ADMIN);

		verify(this.listings).hide(LISTING, ADMIN, "Wrong crop");
		verify(this.notifier).listingHidden(BEANS, "Wrong crop", ACTION);
		verify(this.listings).remove(LISTING, ADMIN, "Not real");
		verify(this.notifier).listingRemoved(BEANS, "Not real", ACTION);
		// Open reports stay in the queue
		verify(this.queries, never()).close(any(), anyBoolean(), anyLong(), anyString(), anyLong());
	}

	@Test
	void onlyTheReportsAboutTheChosenListingAreAnswered() {
		// The seller was reported from two listings, the newest report is about the other
		// one
		givenReports(aboutSeller(5, 11, LISTING), aboutSeller(6, 12, OTHER_LISTING));

		this.service.decide(6, ReportDecision.HIDE_LISTING, LISTING, "Not real", ADMIN);

		verify(this.listings).hide(LISTING, ADMIN, "Not real");
		verify(this.queries).close(List.of(5L), false, ADMIN, "Not real", ACTION);
		verify(this.notifier).reportReviewed(11, ACTION);
		verify(this.notifier, never()).reportReviewed(12, ACTION);
	}

	@Test
	void theAdministratorSaysWhichOfTwoListingsToHide() {
		givenReports(aboutSeller(5, 11, LISTING), aboutSeller(6, 12, OTHER_LISTING));

		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.decide(6, ReportDecision.HIDE_LISTING, null, "Not real", ADMIN));
		// Not in these reports, or answered already
		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.decide(6, ReportDecision.HIDE_LISTING, 999L, "Not real", ADMIN));

		verify(this.listings, never()).hide(anyLong(), anyLong(), anyString());
		verify(this.queries, never()).close(any(), anyBoolean(), anyLong(), anyString(), anyLong());
	}

	@Test
	void reportsAboutARemovedListingJoinTheRemoval() {
		given(this.listings.findListings(Set.of(LISTING))).willReturn(Map.of(LISTING, beans("REMOVED")));
		given(this.queries.findLastTakeDown(LISTING)).willReturn(Optional.of(ACTION));
		givenReports(aboutSeller(5, 11, LISTING), aboutSeller(6, 12, OTHER_LISTING));

		this.service.decide(6, ReportDecision.ALREADY_HANDLED, LISTING, " Removed before ", ADMIN);

		verify(this.queries).close(List.of(5L), false, ADMIN, "Removed before", ACTION);
		verify(this.audit).alreadyHandled(LISTING, 1, ADMIN, "Removed before");
		verify(this.notifier).reportReviewed(11, ACTION);
		// No second decision, and the seller hears nothing new
		verify(this.queries, never()).insertAction(anyLong(), any(), any(), anyLong(), anyString());
		verify(this.notifier, never()).listingRemoved(any(), anyString(), anyLong());
	}

	@Test
	void reportsAboutAListingThatIsStillForSaleNeedADecision() {
		givenReports(aboutListing(5, 11));

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.decide(5, ReportDecision.ALREADY_HANDLED, null, "Done", ADMIN))
			.withMessage(ModerationService.NOT_TAKEN_DOWN);

		verify(this.queries, never()).close(any(), anyBoolean(), anyLong(), anyString(), anyLong());
	}

	@Test
	void anUnknownListingIsNotFound() {
		assertThatExceptionOfType(NotFoundException.class)
			.isThrownBy(() -> this.service.removeListing(999, "Test", ADMIN));
	}

	@Test
	void removingOneOfTwoListingsKeepsTheOtherReportOpen() {
		givenReports(aboutSeller(5, 11, LISTING), aboutSeller(6, 12, OTHER_LISTING));

		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.decide(6, ReportDecision.REMOVE_LISTING, null, "Not real", ADMIN));
		this.service.decide(6, ReportDecision.REMOVE_LISTING, LISTING, "Not real", ADMIN);

		verify(this.listings, times(1)).remove(LISTING, ADMIN, "Not real");
		verify(this.queries).close(List.of(5L), false, ADMIN, "Not real", ACTION);
	}

	@Test
	void aWarningAnswersTheReportsFromAllListings() {
		givenReports(aboutSeller(5, 11, LISTING), aboutSeller(6, 12, OTHER_LISTING));

		this.service.decide(6, ReportDecision.WARN, null, "Use real photos", ADMIN);

		verify(this.queries).close(List.of(5L, 6L), false, ADMIN, "Use real photos", ACTION);
	}

	@Test
	void aWarningGoesToTheSellerOfTheListing() {
		givenReports(aboutListing(5, 11));

		this.service.decide(5, ReportDecision.WARN, null, "Use a real photo", ADMIN);

		verify(this.audit).warned(SELLER, ADMIN, "Use a real photo");
		verify(this.queries).insertAction(ADMIN, ModerationAction.WARN, ReportTarget.USER, SELLER, "Use a real photo");
		verify(this.notifier).warned(SELLER, "Use a real photo", ACTION);
	}

	@Test
	void aDismissedCaseChangesNothingForTheSeller() {
		givenReports(aboutSeller(5, 11));

		this.service.decide(5, ReportDecision.DISMISS, null, "Nothing wrong", ADMIN);

		verify(this.queries).close(List.of(5L), true, ADMIN, "Nothing wrong", ACTION);
		verify(this.notifier, never()).warned(anyLong(), anyString(), anyLong());
		verifyNoInteractions(this.accounts);
	}

	@Test
	void aReportedSellerCanBeSuspended() {
		givenReports(aboutSeller(5, 11));

		this.service.decide(5, ReportDecision.SUSPEND_USER, null, "Fraud", ADMIN);

		verify(this.accounts).suspend(SELLER, ADMIN, "Fraud");
		verify(this.queries).insertAction(ADMIN, ModerationAction.SUSPEND_USER, ReportTarget.USER, SELLER, "Fraud");
	}

	@Test
	void theFirstAdministratorDecides() {
		ReportRow report = aboutListing(5, 11);
		given(this.queries.findReport(5)).willReturn(Optional.of(report));
		given(this.queries.lockOpenUpTo(report)).willReturn(List.of());

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.decide(5, ReportDecision.WARN, null, "Late", ADMIN))
			.withMessage(ModerationService.HANDLED);

		verifyNoInteractions(this.notifier, this.audit);
	}

	@Test
	void nobodyDecidesAboutThemselves() {
		givenReports(aboutListing(5, 11));

		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.decide(5, ReportDecision.DISMISS, null, "I am fine", SELLER))
			.withMessage(ModerationService.OWN_CASE);
		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.showAgain(LISTING, "I am fine", SELLER));
		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.hideListing(LISTING, "I am fine", SELLER));
		assertThatExceptionOfType(ConflictException.class)
			.isThrownBy(() -> this.service.removeListing(LISTING, "I am fine", SELLER))
			.withMessage(ModerationService.OWN_LISTING);

		verify(this.queries, never()).insertAction(anyLong(), any(), any(), anyLong(), anyString());
	}

	@Test
	void anUnknownReportIsNotFound() {
		given(this.queries.findReport(5)).willReturn(Optional.empty());

		assertThatExceptionOfType(NotFoundException.class)
			.isThrownBy(() -> this.service.decide(5, ReportDecision.WARN, null, "Test", ADMIN));
	}

	private static ModeratedListing beans(String status) {
		return new ModeratedListing(LISTING, SELLER, NAMES, null, NAMES, BigDecimal.TEN, NAMES, null, status,
				List.of());
	}

	private void givenReports(ReportRow... reports) {
		ReportRow newest = reports[reports.length - 1];
		given(this.queries.findReport(newest.id())).willReturn(Optional.of(newest));
		given(this.queries.lockOpenUpTo(newest)).willReturn(List.of(reports));
	}

	private static ReportRow aboutListing(long id, long reporter) {
		return new ReportRow(id, reporter, ReportTarget.LISTING, LISTING, null, ReportReason.FAKE, null, Instant.EPOCH);
	}

	private static ReportRow aboutSeller(long id, long reporter) {
		return aboutSeller(id, reporter, LISTING);
	}

	private static ReportRow aboutSeller(long id, long reporter, long listing) {
		return new ReportRow(id, reporter, ReportTarget.USER, SELLER, listing, ReportReason.ABUSE, null, Instant.EPOCH);
	}

}
