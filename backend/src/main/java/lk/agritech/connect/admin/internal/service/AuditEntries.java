package lk.agritech.connect.admin.internal.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import lk.agritech.connect.accounts.AccountsApi;
import lk.agritech.connect.admin.internal.web.dto.AuditLogEntryResponse;
import lk.agritech.connect.shared.audit.AuditRecord;

import org.springframework.stereotype.Component;

/** Adds the names of the people to rows of the audit history, for administrators. */
@Component
class AuditEntries {

	private final AccountsApi accounts;

	AuditEntries(AccountsApi accounts) {
		this.accounts = accounts;
	}

	/** The same rows in the same order. */
	List<AuditLogEntryResponse> withNames(List<AuditRecord> rows) {
		Map<Long, String> names = this.accounts
			.findNames(rows.stream().map(AuditRecord::actorId).filter(Objects::nonNull).distinct().toList());
		return rows.stream()
			.map((row) -> new AuditLogEntryResponse(row.id(), row.actorId(),
					(row.actorId() != null) ? names.get(row.actorId()) : null, row.action(), row.entity(),
					row.entityId(), row.reason(), row.before(), row.after(), row.createdAt()))
			.toList();
	}

}
