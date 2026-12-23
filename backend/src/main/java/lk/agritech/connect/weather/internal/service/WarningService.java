package lk.agritech.connect.weather.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.masterdata.MasterDataService;
import lk.agritech.connect.weather.internal.domain.DistrictTown;
import lk.agritech.connect.weather.internal.domain.WarningContent;
import lk.agritech.connect.weather.internal.domain.WarningRules;
import lk.agritech.connect.weather.internal.repository.WarningQueries;
import lk.agritech.connect.weather.internal.repository.WarningRow;
import lk.agritech.connect.weather.internal.web.dto.AdminWeatherWarningListResponse;
import lk.agritech.connect.weather.internal.web.dto.AdminWeatherWarningResponse;
import lk.agritech.connect.weather.internal.web.dto.WeatherWarningResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Official severe-weather warnings (ATC-035), typed in by an administrator from the text
 * of the Department of Meteorology. Farmers see a warning only while it is active. A
 * wrong or cancelled one is corrected or ended, with a reason, and never deleted.
 * <p>
 * Not cached: a new or ended warning must show at once.
 */
@Service
public class WarningService {

	private final WarningQueries queries;

	private final MasterDataService masterData;

	private final WarningAuditTrail audit;

	private final Clock clock;

	@Autowired
	public WarningService(WarningQueries queries, MasterDataService masterData, WarningAuditTrail audit) {
		this(queries, masterData, audit, Clock.systemUTC());
	}

	WarningService(WarningQueries queries, MasterDataService masterData, WarningAuditTrail audit, Clock clock) {
		this.queries = queries;
		this.masterData = masterData;
		this.audit = audit;
		this.clock = clock;
	}

	/**
	 * The active warnings of a district, most severe first.
	 * @throws NotFoundException when the district does not exist
	 */
	@Transactional(readOnly = true)
	public List<WeatherWarningResponse> activeIn(int districtId) {
		if (DistrictTown.ofDistrict(districtId).isEmpty()) {
			throw new NotFoundException("District");
		}
		return this.queries.findActive(districtId, this.clock.instant())
			.stream()
			.map(WeatherWarningResponse::of)
			.toList();
	}

	/** One page of all warnings, also the ones that are over. */
	@Transactional(readOnly = true)
	public AdminWeatherWarningListResponse list(int page, int size) {
		Instant now = this.clock.instant();
		long totalItems = this.queries.count();
		List<AdminWeatherWarningResponse> items = this.queries.findPage(size, (long) page * size)
			.stream()
			.map((row) -> AdminWeatherWarningResponse.of(row, now))
			.toList();
		int totalPages = (int) ((totalItems + size - 1) / size);
		return new AdminWeatherWarningListResponse(items, page, size, totalItems, totalPages);
	}

	/** Adds a warning. Farmers see it at once. */
	@Transactional
	public AdminWeatherWarningResponse add(WarningContent content, long adminId) {
		Instant now = now();
		check(content, Set.of(), now);
		long id = this.queries.insert(content, now);
		this.audit.added(id, content, adminId, now);
		return AdminWeatherWarningResponse.of(find(id), now);
	}

	/**
	 * Corrects an active warning. One that is over stays as it was.
	 * @param version the version the administrator opened: when somebody changed the
	 * warning since then, nothing is saved, so their change is not lost
	 */
	@Transactional
	public AdminWeatherWarningResponse correct(long id, WarningContent content, int version, String reason,
			long adminId) {
		Instant now = now();
		WarningRow saved = findActive(id, now);
		if (saved.version() != version) {
			throw new ConflictException("This warning was changed in the meantime. Look at it again, then try again.");
		}
		WarningContent before = saved.content();
		if (content.equals(before)) {
			throw new ConflictException("Nothing was changed. Change the warning first.");
		}
		check(content, Set.copyOf(before.districtIds()), now);
		this.queries.update(id, content, now);
		this.audit.corrected(id, before, content, adminId, now, reason);
		return AdminWeatherWarningResponse.of(find(id), now);
	}

	/** Ends an active warning now, so farmers no longer see it. */
	@Transactional
	public AdminWeatherWarningResponse end(long id, String reason, long adminId) {
		Instant now = now();
		WarningContent before = findActive(id, now).content();
		this.queries.end(id, now);
		this.audit.ended(id, before, adminId, now, reason);
		return AdminWeatherWarningResponse.of(find(id), now);
	}

	/** Whole seconds, the same as the times in {@link WarningContent}. */
	private Instant now() {
		return this.clock.instant().truncatedTo(ChronoUnit.SECONDS);
	}

	private WarningRow find(long id) {
		return this.queries.findForUpdate(id).orElseThrow(() -> new NotFoundException("Weather warning"));
	}

	private WarningRow findActive(long id, Instant now) {
		WarningRow warning = find(id);
		if (!WarningRules.isActive(warning.content().issuedAt(), warning.content().validUntil(), now)) {
			throw new ConflictException("This warning is over and can no longer be changed. Add a new one instead.");
		}
		return warning;
	}

	/**
	 * The checks that need the clock or the database.
	 * @param savedDistricts districts the warning has now: it keeps one that was
	 * deactivated later
	 */
	private void check(WarningContent content, Set<Integer> savedDistricts, Instant now) {
		List<InvalidField> invalid = new ArrayList<>(WarningRules.checkTimes(content, now));
		Set<Integer> allowed = this.masterData.listDistricts(false)
			.stream()
			.map((district) -> (int) district.id())
			.collect(Collectors.toSet());
		allowed.addAll(savedDistricts);
		if (!allowed.containsAll(content.districtIds())) {
			invalid.add(new InvalidField("districtIds", "Choose districts from the list."));
		}
		if (!invalid.isEmpty()) {
			throw new InvalidInputException(invalid);
		}
	}

}
