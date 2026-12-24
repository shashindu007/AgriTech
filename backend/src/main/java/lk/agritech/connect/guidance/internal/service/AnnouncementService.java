package lk.agritech.connect.guidance.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import lk.agritech.connect.accounts.UserDistrictsApi;
import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.guidance.internal.domain.AnnouncementRules;
import lk.agritech.connect.guidance.internal.domain.AnnouncementState;
import lk.agritech.connect.guidance.internal.domain.AudienceRole;
import lk.agritech.connect.guidance.internal.repository.AnnouncementQueries;
import lk.agritech.connect.guidance.internal.repository.AnnouncementRow;
import lk.agritech.connect.guidance.internal.web.dto.AdminAnnouncementListResponse;
import lk.agritech.connect.guidance.internal.web.dto.AdminAnnouncementResponse;
import lk.agritech.connect.guidance.internal.web.dto.AnnouncementResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Official announcements (ATC-095). Only administrators publish them. A user sees the
 * ones that are shown now and meant for their role and district. A wrong one is corrected
 * or ended, with a reason, and never deleted.
 */
@Service
public class AnnouncementService {

	private final AnnouncementQueries queries;

	private final UserDistrictsApi userDistricts;

	private final MasterDataService masterData;

	private final AnnouncementAuditTrail audit;

	private final Clock clock = Clock.systemUTC();

	AnnouncementService(AnnouncementQueries queries, UserDistrictsApi userDistricts, MasterDataService masterData,
			AnnouncementAuditTrail audit) {
		this.queries = queries;
		this.userDistricts = userDistricts;
		this.masterData = masterData;
		this.audit = audit;
	}

	/** What this user should see today, the newest first. */
	@Transactional(readOnly = true)
	public List<AnnouncementResponse> shownTo(long userId, Collection<AudienceRole> roles) {
		LocalDate today = AnnouncementRules.dayOf(this.clock.instant());
		return this.queries.findShown(today, roles, this.userDistricts.districtsOf(userId))
			.stream()
			.map(AnnouncementResponse::of)
			.toList();
	}

	/**
	 * One page of all announcements, also the planned ones and the ones that are over.
	 */
	@Transactional(readOnly = true)
	public AdminAnnouncementListResponse list(int page, int size) {
		LocalDate today = AnnouncementRules.dayOf(this.clock.instant());
		long totalItems = this.queries.count();
		List<AdminAnnouncementResponse> items = this.queries.findPage(size, (long) page * size)
			.stream()
			.map((row) -> AdminAnnouncementResponse.of(row, today))
			.toList();
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new AdminAnnouncementListResponse(items, page, size, totalItems, totalPages);
	}

	/**
	 * Publishes an announcement. Users see it from its first day.
	 * @throws InvalidInputException when a day or district does not fit (400)
	 */
	@Transactional
	public AdminAnnouncementResponse publish(AnnouncementContent content, long adminId) {
		Instant now = this.clock.instant();
		check(content, null, now);
		long id = this.queries.insert(content, adminId, now);
		this.audit.published(id, content, adminId, now);
		return get(id, now);
	}

	/**
	 * Corrects a planned or shown announcement.
	 * @param version the version the administrator opened: when somebody changed it since
	 * then, nothing is saved, so their change is not lost
	 * @throws InvalidInputException when a day or district does not fit (400)
	 * @throws NotFoundException when it does not exist (404)
	 * @throws ConflictException when it is over, changed in the meantime, or the same as
	 * before (409)
	 */
	@Transactional
	public AdminAnnouncementResponse correct(long id, AnnouncementContent content, int version, String reason,
			long adminId) {
		Instant now = this.clock.instant();
		AnnouncementRow saved = findOpen(id, now);
		if (saved.version() != version) {
			throw new ConflictException(
					"This announcement was changed in the meantime. Look at it again, then try again.");
		}
		if (content.equals(saved.content())) {
			throw new ConflictException("Nothing was changed. Change the announcement first.");
		}
		check(content, saved.content(), now);
		this.queries.update(id, content, now);
		this.audit.corrected(id, saved.content(), content, adminId, now, reason);
		return get(id, now);
	}

	/**
	 * Ends a planned or shown announcement now, so nobody sees it any more.
	 * @throws NotFoundException when it does not exist (404)
	 * @throws ConflictException when it is already over (409)
	 */
	@Transactional
	public AdminAnnouncementResponse end(long id, String reason, long adminId) {
		Instant now = this.clock.instant();
		AnnouncementRow saved = findOpen(id, now);
		this.queries.end(id, now);
		this.audit.ended(id, saved.content(), adminId, now, reason);
		return get(id, now);
	}

	private AdminAnnouncementResponse get(long id, Instant now) {
		return AdminAnnouncementResponse.of(find(id), AnnouncementRules.dayOf(now));
	}

	private AnnouncementRow find(long id) {
		return this.queries.findForUpdate(id).orElseThrow(() -> new NotFoundException("Announcement"));
	}

	private AnnouncementRow findOpen(long id, Instant now) {
		AnnouncementRow row = find(id);
		if (row.state(AnnouncementRules.dayOf(now)) == AnnouncementState.OVER) {
			throw new ConflictException(
					"This announcement is over and can no longer be changed. Add a new one instead.");
		}
		return row;
	}

	/**
	 * The checks that need the clock or the database.
	 * @param saved the announcement before a correction, or null for a new one: it keeps
	 * a past first day and a district that was deactivated later
	 */
	private void check(AnnouncementContent content, AnnouncementContent saved, Instant now) {
		List<InvalidField> invalid = new ArrayList<>(AnnouncementRules.checkDays(content.startsOn(), content.endsOn(),
				(saved != null) ? saved.startsOn() : null, AnnouncementRules.dayOf(now)));
		Set<Integer> allowed = this.masterData.listDistricts(false)
			.stream()
			.map((district) -> (int) district.id())
			.collect(Collectors.toSet());
		if (saved != null) {
			allowed.addAll(saved.districtIds());
		}
		if (!allowed.containsAll(content.districtIds())) {
			invalid.add(new InvalidField("districtIds", "Choose districts from the list."));
		}
		if (!invalid.isEmpty()) {
			throw new InvalidInputException(invalid);
		}
	}

}
