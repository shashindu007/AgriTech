package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.crops.internal.domain.CropStage;
import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.domain.Season;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for crop cycles (ATC-016), with plain SQL. A cycle has no owner column:
 * it belongs to the farmer of its plot. These queries do not check that, so the service
 * asks the farms module first ({@code FarmsApi}).
 */
@Repository
public class CropCycleQueries {

	private static final String SELECT_CYCLES = """
			select c.id, c.plot_id, c.crop_id, c.variety_id, c.season, c.planting_date, c.expected_harvest_date,
			       c.planned_quantity, c.planned_unit_id, c.current_stage, c.status, c.notes,
			       crop.name_en as crop_en, crop.name_si as crop_si, crop.name_ta as crop_ta,
			       v.name as variety_en, v.name_si as variety_si, v.name_ta as variety_ta,
			       u.name_en as unit_en, u.name_si as unit_si, u.name_ta as unit_ta
			from crop_cycles c
			    join crops crop on crop.id = c.crop_id
			    left join crop_varieties v on v.id = c.variety_id
			    left join units u on u.id = c.planned_unit_id
			""";

	/** Active cycles first, then the latest planting. */
	private static final String LIST_FOR_PLOTS = SELECT_CYCLES + """
			where c.plot_id in (:plotIds)
			order by (c.status = 'ACTIVE') desc, c.planting_date desc, c.id desc
			""";

	private static final String LIST_ACTIVE = SELECT_CYCLES + "where c.status = 'ACTIVE' order by c.id";

	private static final String COUNT_ACTIVE = "select count(*) from crop_cycles where status = 'ACTIVE'";

	private static final String FIND = SELECT_CYCLES + "where c.id = :id";

	private static final String INSERT = """
			insert into crop_cycles (plot_id, crop_id, variety_id, season, planting_date, expected_harvest_date,
			                         planned_quantity, planned_unit_id, current_stage, status, notes)
			values (:plotId, :cropId, :varietyId, :season, :plantingDate, :expectedHarvestDate,
			        :plannedQuantity, :plannedUnitId, :stage, 'ACTIVE', :notes)
			returning id
			""";

	private static final String INSERT_STAGE_CHANGE = """
			insert into crop_stage_changes (crop_cycle_id, stage, changed_by) values (:cycleId, :stage, :changedBy)
			""";

	private static final String LIST_STAGE_CHANGES = """
			select stage, changed_at from crop_stage_changes where crop_cycle_id = :cycleId order by changed_at, id
			""";

	private static final String FIND_FINISH_TIMES = """
			select crop_cycle_id, max(changed_at) as finished_at from crop_stage_changes
			where crop_cycle_id in (:cycleIds) and stage = 'COMPLETED'
			group by crop_cycle_id
			""";

	private static final String LIST_STAGE_CHANGES_BETWEEN = """
			select crop_cycle_id, stage, changed_at from crop_stage_changes
			where crop_cycle_id in (:cycleIds) and changed_at >= :from and changed_at < :until
			order by changed_at, id
			""";

	/**
	 * Only an active cycle in another stage, so two taps on Save write one stage change.
	 */
	private static final String CHANGE_STAGE = """
			update crop_cycles set current_stage = :stage, status = :status, updated_at = now()
			where id = :id and status = 'ACTIVE' and current_stage <> :stage
			""";

	/** Only an active cycle: one that was finished a moment ago is not changed. */
	private static final String UPDATE_ACTIVE = """
			update crop_cycles
			set variety_id = :varietyId, season = :season, planting_date = :plantingDate,
			    expected_harvest_date = :expectedHarvestDate, planned_quantity = :plannedQuantity,
			    planned_unit_id = :plannedUnitId, notes = :notes, updated_at = now()
			where id = :id and status = 'ACTIVE'
			""";

	private final JdbcClient jdbc;

	CropCycleQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The cycles on these plots; none for no plots. */
	public List<CropCycleRow> listForPlots(Collection<Long> plotIds) {
		if (plotIds.isEmpty()) {
			return List.of();
		}
		return this.jdbc.sql(LIST_FOR_PLOTS).param("plotIds", plotIds).query(CropCycleQueries::row).list();
	}

	/** The active cycles of all farmers, for background jobs (ATC-034). */
	public List<CropCycleRow> listActive() {
		return this.jdbc.sql(LIST_ACTIVE).query(CropCycleQueries::row).list();
	}

	/** How many crops all farmers grow now (ATC-096). */
	public long countActive() {
		return this.jdbc.sql(COUNT_ACTIVE).query(Long.class).single();
	}

	/** Any cycle with this ID. The caller checks that its plot is the farmer's. */
	public Optional<CropCycleRow> find(long cycleId) {
		return this.jdbc.sql(FIND).param("id", cycleId).query(CropCycleQueries::row).optional();
	}

	/** Saves an active cycle in its first stage. */
	public long insert(long plotId, int cropId, CropStage stage, Plan plan) {
		return withPlan(this.jdbc.sql(INSERT), plan).param("plotId", plotId)
			.param("cropId", cropId)
			.param("stage", stage.name())
			.query(Long.class)
			.single();
	}

	public void insertStageChange(long cycleId, CropStage stage, long changedBy) {
		this.jdbc.sql(INSERT_STAGE_CHANGE)
			.param("cycleId", cycleId)
			.param("stage", stage.name())
			.param("changedBy", changedBy)
			.update();
	}

	/** The stages the cycle went through, the oldest first. */
	public List<StageChange> listStageChanges(long cycleId) {
		return this.jdbc.sql(LIST_STAGE_CHANGES).param("cycleId", cycleId).query(CropCycleQueries::stageChange).list();
	}

	/**
	 * When these cycles were completed (ATC-025).
	 * @return the time by cycle ID; a cycle that was not completed is left out
	 */
	public Map<Long, Instant> findFinishTimes(Collection<Long> cycleIds) {
		Map<Long, Instant> times = new HashMap<>();
		if (!cycleIds.isEmpty()) {
			this.jdbc.sql(FIND_FINISH_TIMES).param("cycleIds", cycleIds).query((row) -> {
				times.put(row.getLong("crop_cycle_id"), row.getObject("finished_at", OffsetDateTime.class).toInstant());
			});
		}
		return times;
	}

	/**
	 * The stage changes of these cycles in this time, the oldest first (ATC-024).
	 * @param cycleIds at least one
	 * @param until this moment itself is not included
	 */
	public List<OfCycle<StageChange>> listStageChanges(Collection<Long> cycleIds, Instant from, Instant until) {
		return this.jdbc.sql(LIST_STAGE_CHANGES_BETWEEN)
			.param("cycleIds", cycleIds)
			.param("from", from.atOffset(ZoneOffset.UTC))
			.param("until", until.atOffset(ZoneOffset.UTC))
			.query((row, number) -> new OfCycle<>(row.getLong("crop_cycle_id"), stageChange(row, number)))
			.list();
	}

	/**
	 * @return whether the stage was changed (false when the cycle is finished or already
	 * in this stage)
	 */
	public boolean changeStage(long cycleId, CropStage stage, CycleStatus status) {
		return this.jdbc.sql(CHANGE_STAGE)
			.param("id", cycleId)
			.param("stage", stage.name())
			.param("status", status.name())
			.update() == 1;
	}

	/**
	 * @return whether the cycle was changed (false when it is not active any more)
	 */
	public boolean updateActive(long cycleId, Plan plan) {
		return withPlan(this.jdbc.sql(UPDATE_ACTIVE), plan).param("id", cycleId).update() == 1;
	}

	private static JdbcClient.StatementSpec withPlan(JdbcClient.StatementSpec statement, Plan plan) {
		return statement.param("varietyId", plan.varietyId())
			.param("season", (plan.season() != null) ? plan.season().name() : null)
			.param("plantingDate", plan.plantingDate())
			.param("expectedHarvestDate", plan.expectedHarvestDate())
			.param("plannedQuantity", plan.plannedQuantity())
			.param("plannedUnitId", plan.plannedUnitId())
			.param("notes", plan.notes());
	}

	private static StageChange stageChange(ResultSet row, int number) throws SQLException {
		return new StageChange(CropStage.valueOf(row.getString("stage")),
				row.getObject("changed_at", OffsetDateTime.class).toInstant());
	}

	private static CropCycleRow row(ResultSet row, int number) throws SQLException {
		String season = row.getString("season");
		// getObject keeps an empty unit as null (getShort would turn it into 0)
		Integer unitId = row.getObject("planned_unit_id", Integer.class);
		Plan plan = new Plan(row.getObject("variety_id", Integer.class),
				(season != null) ? Season.valueOf(season) : null, row.getObject("planting_date", LocalDate.class),
				row.getObject("expected_harvest_date", LocalDate.class), row.getBigDecimal("planned_quantity"),
				(unitId != null) ? unitId.shortValue() : null, row.getString("notes"));
		return new CropCycleRow(row.getLong("id"), row.getLong("plot_id"), row.getInt("crop_id"), names(row, "crop"),
				names(row, "variety"), names(row, "unit"), plan, CropStage.valueOf(row.getString("current_stage")),
				CycleStatus.valueOf(row.getString("status")));
	}

	/** The names of a joined list item, or null when the cycle has none. */
	private static TranslatedNames names(ResultSet row, String item) throws SQLException {
		String english = row.getString(item + "_en");
		return (english != null)
				? new TranslatedNames(english, row.getString(item + "_si"), row.getString(item + "_ta")) : null;
	}

	/** What the farmer plans and may change later. */
	public record Plan(Integer varietyId, Season season, LocalDate plantingDate, LocalDate expectedHarvestDate,
			BigDecimal plannedQuantity, Short plannedUnitId, String notes) {

	}

	/** When a cycle moved to a stage. */
	public record StageChange(CropStage stage, Instant changedAt) {

	}

	/** One cycle, with the names of its crop, variety and unit. */
	public record CropCycleRow(long id, long plotId, int cropId, TranslatedNames crop, TranslatedNames variety,
			TranslatedNames plannedUnit, Plan plan, CropStage stage, CycleStatus status) {

	}

}
