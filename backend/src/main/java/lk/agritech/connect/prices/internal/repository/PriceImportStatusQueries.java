package lk.agritech.connect.prices.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.UpdateFrequency;
import lk.agritech.connect.prices.internal.web.dto.LatestPriceImportResponse;
import lk.agritech.connect.prices.internal.web.dto.PriceImportProblemResponse;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reads how the price imports went (ATC-094), with plain SQL. */
@Repository
public class PriceImportStatusQueries {

	/**
	 * One row for each source, also without prices. The newest report counts, not the
	 * newest upload: an old report can be uploaded today.
	 */
	private static final String SELECT_LATEST = """
			select distinct on (s.id) s.code, s.name, s.update_frequency, r.report_date,
			       coalesce(r.prices_saved, 0) as prices_saved, r.saved_at
			from price_sources s
			    left join (select source_id, report_date, sum(rows_imported) as prices_saved,
			                      max(finished_at) as saved_at
			               from price_imports
			               where rows_imported > 0
			               group by source_id, report_date) r on r.source_id = s.id
			order by s.id, r.report_date desc nulls last
			""";

	private static final String WITH_PROBLEMS = " where i.status in ('PARTIAL', 'FAILED')";

	private static final String COUNT_PROBLEMS = "select count(*) from price_imports i" + WITH_PROBLEMS;

	private static final String SELECT_PROBLEMS = """
			select i.id, s.name, i.report_date, i.method, i.status, i.rows_imported, i.rows_rejected, i.finished_at,
			       i.error_message
			from price_imports i
			    join price_sources s on s.id = i.source_id
			""" + WITH_PROBLEMS + " order by i.id desc limit :limit offset :offset";

	private final JdbcClient jdbc;

	PriceImportStatusQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The newest report with saved prices of every source. */
	public List<LatestPriceImportResponse> findLatest() {
		return this.jdbc.sql(SELECT_LATEST).query(PriceImportStatusQueries::latest).list();
	}

	public long countProblems() {
		return this.jdbc.sql(COUNT_PROBLEMS).query(Long.class).single();
	}

	/** Imports that rejected at least one row, newest first. */
	public List<PriceImportProblemResponse> findProblems(int limit, long offset) {
		return this.jdbc.sql(SELECT_PROBLEMS)
			.param("limit", limit)
			.param("offset", offset)
			.query(PriceImportStatusQueries::problem)
			.list();
	}

	private static LatestPriceImportResponse latest(ResultSet row, int number) throws SQLException {
		String frequency = row.getString("update_frequency");
		return new LatestPriceImportResponse(row.getString("code"), row.getString("name"),
				(frequency != null) ? UpdateFrequency.valueOf(frequency) : null,
				row.getObject("report_date", LocalDate.class), row.getLong("prices_saved"), instant(row, "saved_at"));
	}

	private static PriceImportProblemResponse problem(ResultSet row, int number) throws SQLException {
		String errors = row.getString("error_message");
		return new PriceImportProblemResponse(row.getLong("id"), row.getString("name"),
				row.getObject("report_date", LocalDate.class), ImportMethod.valueOf(row.getString("method")),
				ImportStatus.valueOf(row.getString("status")), row.getInt("rows_imported"), row.getInt("rows_rejected"),
				instant(row, "finished_at"), (errors != null) ? errors.lines().toList() : List.of());
	}

	private static Instant instant(ResultSet row, String column) throws SQLException {
		OffsetDateTime time = row.getObject(column, OffsetDateTime.class);
		return (time != null) ? time.toInstant() : null;
	}

}
