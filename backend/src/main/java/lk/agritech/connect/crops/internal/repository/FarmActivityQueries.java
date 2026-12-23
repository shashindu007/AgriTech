package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.crops.internal.domain.ActivityType;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for farm activities (ATC-018, ATC-019), with plain SQL. These queries do
 * not check the owner, so the service checks the crop cycle first.
 */
@Repository
public class FarmActivityQueries {

	private static final String SELECT_ACTIVITIES = """
			select a.id, a.crop_cycle_id, a.activity_type, a.activity_date, a.water_amount, a.water_unit_id, a.notes,
			       u.name_en, u.name_si, u.name_ta,
			       used.product_name, used.quantity, used.unit_id,
			       used_unit.name_en as used_unit_en, used_unit.name_si as used_unit_si, used_unit.name_ta as used_unit_ta,
			       cost.amount_lkr
			from farm_activities a
			    left join units u on u.id = a.water_unit_id
			    left join input_usages used on used.activity_id = a.id and used.input_type = 'FERTILIZER'
			    left join units used_unit on used_unit.id = used.unit_id
			    left join expenses cost on cost.id = used.expense_id
			""";

	private static final String LIST = SELECT_ACTIVITIES + """
			where a.crop_cycle_id = :cycleId
			order by a.activity_date desc, a.id desc
			""";

	private static final String LIST_BETWEEN = SELECT_ACTIVITIES + """
			where a.crop_cycle_id in (:cycleIds) and a.activity_date between :from and :to
			order by a.activity_date, a.id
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

	/**
	 * The work done of these cycles from the first to the last day, in date order
	 * (ATC-024).
	 * @param cycleIds at least one
	 */
	public List<OfCycle<ActivityRow>> listBetween(Collection<Long> cycleIds, LocalDate from, LocalDate to) {
		return this.jdbc.sql(LIST_BETWEEN)
			.param("cycleIds", cycleIds)
			.param("from", from)
			.param("to", to)
			.query((row, number) -> new OfCycle<>(row.getLong("crop_cycle_id"), row(row, number)))
			.list();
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
		return new ActivityRow(row.getLong("id"), work, unit, fertilizer(row));
	}

	/** The fertilizer of a fertilizing activity, or null for other work. */
	private static Fertilizer fertilizer(ResultSet row) throws SQLException {
		String product = row.getString("product_name");
		if (product == null) {
			return null;
		}
		TranslatedNames unit = new TranslatedNames(row.getString("used_unit_en"), row.getString("used_unit_si"),
				row.getString("used_unit_ta"));
		return new Fertilizer(product, row.getBigDecimal("quantity"), row.getShort("unit_id"), unit,
				row.getBigDecimal("amount_lkr"));
	}

	/** The work the farmer entered. */
	public record Work(ActivityType type, LocalDate date, BigDecimal waterAmount, Short waterUnitId, String notes) {

	}

	/** Used fertilizer. The cost is null when the farmer entered none. */
	public record Fertilizer(String productName, BigDecimal quantity, short unitId, TranslatedNames unit,
			BigDecimal costLkr) {

	}

	/** Saved work, with the names of its water unit and its fertilizer (null without). */
	public record ActivityRow(long id, Work work, TranslatedNames waterUnit, Fertilizer fertilizer) {

	}

}
