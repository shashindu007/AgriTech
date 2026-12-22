package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.crops.internal.domain.ActivityType;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for farm activities (ATC-018), with plain SQL. These queries do not check
 * the owner, so the service checks the crop cycle first.
 */
@Repository
public class FarmActivityQueries {

	private static final String SELECT_ACTIVITIES = """
			select a.id, a.activity_type, a.activity_date, a.water_amount, a.water_unit_id, a.notes,
			       u.name_en, u.name_si, u.name_ta
			from farm_activities a
			    left join units u on u.id = a.water_unit_id
			""";

	private static final String LIST = SELECT_ACTIVITIES + """
			where a.crop_cycle_id = :cycleId
			order by a.activity_date desc, a.id desc
			""";

	private static final String FIND = SELECT_ACTIVITIES + "where a.id = :id";

	/**
	 * Only for an active cycle. The lock makes a stage change to "completed" wait, so no
	 * work is added to a cycle that is finished at the same moment.
	 */
	private static final String INSERT = """
			insert into farm_activities (crop_cycle_id, activity_type, activity_date, water_amount, water_unit_id, notes)
			select c.id, :type, :date, :waterAmount, :waterUnitId, :notes
			from crop_cycles c
			where c.id = :cycleId and c.status = 'ACTIVE'
			for share
			returning id
			""";

	private final JdbcClient jdbc;

	FarmActivityQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The work done for a cycle, the latest first. */
	public List<ActivityRow> list(long cycleId) {
		return this.jdbc.sql(LIST).param("cycleId", cycleId).query(FarmActivityQueries::row).list();
	}

	public ActivityRow get(long activityId) {
		return this.jdbc.sql(FIND).param("id", activityId).query(FarmActivityQueries::row).single();
	}

	/**
	 * @return the ID of the new activity, or empty when the cycle is not active any more
	 */
	public Optional<Long> insert(long cycleId, Work work) {
		return this.jdbc.sql(INSERT)
			.param("cycleId", cycleId)
			.param("type", work.type().name())
			.param("date", work.date())
			.param("waterAmount", work.waterAmount(), Types.NUMERIC)
			.param("waterUnitId", work.waterUnitId(), Types.SMALLINT)
			.param("notes", work.notes(), Types.VARCHAR)
			.query(Long.class)
			.optional();
	}

	private static ActivityRow row(ResultSet row, int number) throws SQLException {
		// getObject keeps an empty unit as null (getShort would turn it into 0)
		Integer unitId = row.getObject("water_unit_id", Integer.class);
		TranslatedNames unit = (unitId != null)
				? new TranslatedNames(row.getString("name_en"), row.getString("name_si"), row.getString("name_ta"))
				: null;
		Work work = new Work(ActivityType.valueOf(row.getString("activity_type")),
				row.getObject("activity_date", LocalDate.class), row.getBigDecimal("water_amount"),
				(unitId != null) ? unitId.shortValue() : null, row.getString("notes"));
		return new ActivityRow(row.getLong("id"), work, unit);
	}

	/** The work the farmer entered. */
	public record Work(ActivityType type, LocalDate date, BigDecimal waterAmount, Short waterUnitId, String notes) {

	}

	/** Saved work, with the names of its water unit (null without one). */
	public record ActivityRow(long id, Work work, TranslatedNames waterUnit) {

	}

}
