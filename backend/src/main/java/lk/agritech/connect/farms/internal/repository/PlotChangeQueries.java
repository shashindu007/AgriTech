package lk.agritech.connect.farms.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import lk.agritech.connect.farms.internal.domain.PlotChangeKind;
import lk.agritech.connect.farms.internal.domain.PlotField;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The {@code plot_changes} table (ATC-015), with plain SQL. The caller checks that the
 * plot belongs to the farmer first.
 */
@Repository
public class PlotChangeQueries {

	private static final String INSERT = """
			insert into plot_changes (plot_id, changed_by, kind, field, old_value, new_value)
			values (:plotId, :changedBy, :kind, :field, :oldValue, :newValue)
			""";

	private static final String LIST = """
			select changed_at, kind, field, old_value, new_value
			from plot_changes
			where plot_id = :plotId
			order by changed_at desc, id
			limit :limit
			""";

	private final JdbcClient jdbc;

	PlotChangeQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * @param field null unless the kind is {@link PlotChangeKind#CHANGED}
	 */
	public void insert(long plotId, long changedBy, PlotChangeKind kind, PlotField field, String oldValue,
			String newValue) {
		this.jdbc.sql(INSERT)
			.param("plotId", plotId)
			.param("changedBy", changedBy)
			.param("kind", kind.name())
			.param("field", (field != null) ? field.name() : null)
			.param("oldValue", oldValue)
			.param("newValue", newValue)
			.update();
	}

	/** Newest save first; the changes of one save in the order they were made. */
	public List<ChangeRow> list(long plotId, int limit) {
		return this.jdbc.sql(LIST).param("plotId", plotId).param("limit", limit).query(PlotChangeQueries::row).list();
	}

	private static ChangeRow row(ResultSet rs, int rowNum) throws SQLException {
		String field = rs.getString("field");
		return new ChangeRow(rs.getObject("changed_at", OffsetDateTime.class).toInstant(),
				PlotChangeKind.valueOf(rs.getString("kind")), (field != null) ? PlotField.valueOf(field) : null,
				rs.getString("old_value"), rs.getString("new_value"));
	}

	public record ChangeRow(Instant changedAt, PlotChangeKind kind, PlotField field, String oldValue, String newValue) {

	}

}
