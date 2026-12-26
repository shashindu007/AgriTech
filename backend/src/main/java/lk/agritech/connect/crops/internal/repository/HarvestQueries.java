package lk.agritech.connect.crops.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the actual harvests of a crop cycle (ATC-022), with plain SQL. These
 * queries do not check the owner, so the service checks the crop cycle first.
 */
@Repository
public class HarvestQueries {

	private static final String SELECT_HARVESTS = """
			select h.id, h.crop_cycle_id, h.harvest_date, h.quantity, h.unit_id, h.grade_id, h.loss_quantity, h.loss_reason, h.notes,
			       u.name_en, u.name_si, u.name_ta, g.code
			from harvests h
			    join units u on u.id = h.unit_id
			    left join quality_grades g on g.id = h.grade_id
			""";

	private static final String LIST = SELECT_HARVESTS + """
			where h.crop_cycle_id = :cycleId
			order by h.harvest_date desc, h.id desc
			""";

	private static final String FIRST_DATE = """
			select harvest_date from harvests where crop_cycle_id = :cycleId order by harvest_date limit 1
			""";

	private static final String FIND_CYCLE_ID = "select crop_cycle_id from harvests where id = :id";

	private static final String LIST_BETWEEN = SELECT_HARVESTS + """
			where h.crop_cycle_id in (:cycleIds) and h.harvest_date between :from and :to
			order by h.harvest_date, h.id
			""";

	private static final String FIND = SELECT_HARVESTS + "where h.id = :id";

	/**
	 * Only for an active cycle. The lock makes a stage change to "completed" wait, so no
	 * harvest is added to a cycle that is finished at the same moment.
	 */
	private static final String INSERT = """
			insert into harvests (crop_cycle_id, harvest_date, quantity, unit_id, quantity_kg, grade_id, loss_quantity,
			                      loss_reason, notes)
			select c.id, :date, :quantity, :unitId, :quantityKg, :gradeId, :lossQuantity, :lossReason, :notes
			from crop_cycles c
			where c.id = :cycleId and c.status = 'ACTIVE'
			for share
			returning id
			""";

	private static final String SELECT_STOCK = """
			select h.id, h.crop_cycle_id, h.harvest_date, h.unit_id, h.grade_id, g.code,
			       h.quantity - coalesce(h.loss_quantity, 0) - h.quantity_committed as available,
			       u.kind, u.name_en, u.name_si, u.name_ta
			from harvests h
			    join units u on u.id = h.unit_id
			    left join quality_grades g on g.id = h.grade_id
			where h.crop_cycle_id in (:cycleIds)
			""";

	private static final String LIST_STOCK = SELECT_STOCK + """
			and h.quantity - coalesce(h.loss_quantity, 0) - h.quantity_committed > 0
			order by h.harvest_date desc, h.id desc
			""";

	private static final String FIND_STOCK = SELECT_STOCK + "and h.id = :id";

	/**
	 * The check and the change are one statement, so two listings at the same moment can
	 * never take the same produce.
	 */
	private static final String COMMIT = """
			update harvests set quantity_committed = quantity_committed + :quantity, updated_at = now()
			where id = :id and quantity - coalesce(loss_quantity, 0) - quantity_committed >= :quantity
			""";

	private static final String RELEASE = """
			update harvests set quantity_committed = quantity_committed - :quantity, updated_at = now()
			where id = :id and quantity_committed >= :quantity
			""";

	private final JdbcClient jdbc;

	HarvestQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The harvests of a cycle, the latest first. */
	public List<HarvestRow> list(long cycleId) {
		return this.jdbc.sql(LIST).param("cycleId", cycleId).query(HarvestQueries::row).list();
	}

	/** The date of the earliest harvest of a cycle, or empty when it has none. */
	public Optional<LocalDate> firstDate(long cycleId) {
		return this.jdbc.sql(FIRST_DATE).param("cycleId", cycleId).query(LocalDate.class).optional();
	}

	/** The crop cycle of a harvest. */
	public Optional<Long> findCycleId(long harvestId) {
		return this.jdbc.sql(FIND_CYCLE_ID).param("id", harvestId).query(Long.class).optional();
	}

	/**
	 * The harvests of these cycles from the first to the last day, in date order
	 * (ATC-024).
	 * @param cycleIds at least one
	 */
	public List<OfCycle<HarvestRow>> listBetween(Collection<Long> cycleIds, LocalDate from, LocalDate to) {
		return this.jdbc.sql(LIST_BETWEEN)
			.param("cycleIds", cycleIds)
			.param("from", from)
			.param("to", to)
			.query((row, number) -> new OfCycle<>(row.getLong("crop_cycle_id"), row(row, number)))
			.list();
	}

	public HarvestRow get(long harvestId) {
		return this.jdbc.sql(FIND).param("id", harvestId).query(HarvestQueries::row).single();
	}

	/**
	 * @param quantityKg the quantity in kilograms, or null when the unit is not a weight
	 * @return the ID of the new harvest, or empty when the cycle is not active any more
	 */
	public Optional<Long> insert(long cycleId, Harvest harvest, BigDecimal quantityKg) {
		return this.jdbc.sql(INSERT)
			.param("cycleId", cycleId)
			.param("date", harvest.date())
			.param("quantity", harvest.quantity())
			.param("unitId", harvest.unitId())
			.param("quantityKg", quantityKg, Types.NUMERIC)
			.param("gradeId", harvest.gradeId(), Types.INTEGER)
			.param("lossQuantity", harvest.lossQuantity(), Types.NUMERIC)
			.param("lossReason", harvest.lossReason(), Types.VARCHAR)
			.param("notes", harvest.notes(), Types.VARCHAR)
			.query(Long.class)
			.optional();
	}

	/** Harvests of these cycles with something left to list, the latest first. */
	public List<StockRow> listStock(Collection<Long> cycleIds) {
		if (cycleIds.isEmpty()) {
			return List.of();
		}
		return this.jdbc.sql(LIST_STOCK).param("cycleIds", cycleIds).query(HarvestQueries::stock).list();
	}

	/** The harvest when it is of one of these cycles, also when nothing is left. */
	public Optional<StockRow> findStock(long harvestId, Collection<Long> cycleIds) {
		if (cycleIds.isEmpty()) {
			return Optional.empty();
		}
		return this.jdbc.sql(FIND_STOCK)
			.param("cycleIds", cycleIds)
			.param("id", harvestId)
			.query(HarvestQueries::stock)
			.optional();
	}

	/**
	 * Keeps a part of the harvest for a listing.
	 * @return false when less than this quantity is left; then nothing changes
	 */
	public boolean commit(long harvestId, BigDecimal quantity) {
		return this.jdbc.sql(COMMIT).param("id", harvestId).param("quantity", quantity).update() == 1;
	}

	/**
	 * Gives back a part that was kept for a listing.
	 * @return false when less than this quantity was kept; then nothing changes
	 */
	public boolean release(long harvestId, BigDecimal quantity) {
		return this.jdbc.sql(RELEASE).param("id", harvestId).param("quantity", quantity).update() == 1;
	}

	private static StockRow stock(ResultSet row, int number) throws SQLException {
		TranslatedNames unit = new TranslatedNames(row.getString("name_en"), row.getString("name_si"),
				row.getString("name_ta"));
		return new StockRow(row.getLong("id"), row.getLong("crop_cycle_id"),
				row.getObject("harvest_date", LocalDate.class), row.getObject("grade_id", Integer.class),
				row.getString("code"), row.getBigDecimal("available"), row.getShort("unit_id"), row.getString("kind"),
				unit);
	}

	private static HarvestRow row(ResultSet row, int number) throws SQLException {
		// getObject keeps an empty grade as null (getInt would turn it into 0)
		Harvest harvest = new Harvest(row.getObject("harvest_date", LocalDate.class), row.getBigDecimal("quantity"),
				row.getShort("unit_id"), row.getObject("grade_id", Integer.class), row.getBigDecimal("loss_quantity"),
				row.getString("loss_reason"), row.getString("notes"));
		TranslatedNames unit = new TranslatedNames(row.getString("name_en"), row.getString("name_si"),
				row.getString("name_ta"));
		return new HarvestRow(row.getLong("id"), harvest, unit, row.getString("code"));
	}

	/** What the farmer entered. The grade, loss, reason and notes may be null. */
	public record Harvest(LocalDate date, BigDecimal quantity, short unitId, Integer gradeId, BigDecimal lossQuantity,
			String lossReason, String notes) {

	}

	/** What is left of a harvest: without the loss and what is already in listings. */
	public record StockRow(long id, long cycleId, LocalDate date, Integer gradeId, String gradeCode,
			BigDecimal available, short unitId, String unitKind, TranslatedNames unit) {

	}

	/**
	 * A saved harvest, with the names of its unit and the code of its grade (or null).
	 */
	public record HarvestRow(long id, Harvest harvest, TranslatedNames unit, String gradeCode) {

	}

}
