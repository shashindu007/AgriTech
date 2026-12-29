package lk.agritech.connect.admin.internal.service;

import java.util.List;

import lk.agritech.connect.admin.internal.web.dto.AuditLogFilterOptionsResponse;
import lk.agritech.connect.admin.internal.web.dto.AuditLogPageResponse;
import lk.agritech.connect.shared.audit.AuditHistory;
import lk.agritech.connect.shared.audit.AuditRecord;
import lk.agritech.connect.shared.audit.AuditSearch;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The searchable audit history for administrators (ATC-097). Only the controller decides
 * who may call it: every row of every module is here.
 */
@Service
public class AuditLogService {

	/** Rows on one page. */
	public static final int PAGE_SIZE = 20;

	static final String DAYS_REVERSED = "The last day must be on or after the first day.";

	private final AuditHistory history;

	private final AuditEntries entries;

	AuditLogService(AuditHistory history, AuditEntries entries) {
		this.history = history;
		this.entries = entries;
	}

	/**
	 * @param page from 0
	 * @throws InvalidInputException when the last day is before the first day (400)
	 */
	@Transactional(readOnly = true)
	public AuditLogPageResponse search(AuditSearch search, int page) {
		if (search.from() != null && search.to() != null && search.to().isBefore(search.from())) {
			throw new InvalidInputException(List.of(new InvalidField("to", DAYS_REVERSED)));
		}
		long total = this.history.count(search);
		List<AuditRecord> rows = this.history.search(search, PAGE_SIZE, (long) page * PAGE_SIZE);
		return new AuditLogPageResponse(this.entries.withNames(rows), page, PAGE_SIZE, total,
				(int) ((total + PAGE_SIZE - 1) / PAGE_SIZE));
	}

	@Transactional(readOnly = true)
	public AuditLogFilterOptionsResponse filterOptions() {
		return new AuditLogFilterOptionsResponse(this.history.actions(), this.history.entities());
	}

}
