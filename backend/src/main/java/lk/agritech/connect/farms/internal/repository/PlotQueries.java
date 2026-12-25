package lk.agritech.connect.farms.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.farms.OwnedPlot;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for plots, with plain SQL. Every query joins the farm and is limited to
 * one owner, so a plot of another farmer is simply not found. The one exception is
 * {@link #findDistricts}, for background jobs. Archived plots are left out everywhere,
 * except in {@link #listWithArchived}.
 */
@Repository
public class PlotQueries {

	private static final String SELECT_PLOTS = """
			select p.id, p.farm_id, p.name, p.area_value, u.code as area_unit_code, p.area_sq_m, f.district_id
			from plots p
			    join farms f on f.id = p.farm_id
			    join units u on u.id = p.area_unit_id
			where f.farmer_id = :ownerId and p.archived_at is null
			""";

	private static final String LIST = SELECT_PLOTS + " order by lower(f.name), lower(p.name)";

	private static final String LIST_FOR_FARM = SELECT_PLOTS + " and p.farm_id = :farmId order by lower(p.name)";

	private static final String FIND = SELECT_PLOTS + " and p.id = :id";

	private static final String LIST_WITH_ARCHIVED = """
			select p.id, p.name, p.archived_at is not null as removed
			from plots p
			    join farms f on f.id = p.farm_id
			where f.farmer_id = :ownerId
			order by p.id
			""";

	private static final String FIND_DISTRICTS = """
			select p.id, f.district_id
			from plots p
			    join farms f on f.id = p.farm_id
			where p.id in (:plotIds) and p.archived_at is null
			""";

	private static final String FIND_UNIT = """
			select id, code, kind, to_base_factor, is_active from units where code = upper(:code)
			""";

	/** A second plot with the same name on the farm is skipped (409 in the caller). */
	private static final String INSERT = """
			insert into plots (farm_id, name, area_value, area_unit_id, area_sq_m)
			values (:farmId, :name, :areaValue, :unitId, :areaSqM)
			on conflict (farm_id, (lower(name))) where archived_at is null do nothing
			returning id
			""";

	private static final String UPDATE = """
			update plots p
			set name = :name, area_value = :areaValue, area_unit_id = :unitId, area_sq_m = :areaSqM, updated_at = now()
			from farms f
			where p.id = :id and f.id = p.farm_id and f.farmer_id = :ownerId and p.archived_at is null
			""";

	private static final String ARCHIVE = """
			update plots p set archived_at = now(), updated_at = now()
			from farms f
			where p.id = :id and f.id = p.farm_id and f.farmer_id = :ownerId and p.archived_at is null
			""";

	private final JdbcClient jdbc;

	PlotQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** All plots in use of this owner, by farm then plot name. */
	public List<PlotRow> list(long ownerId) {
		return this.jdbc.sql(LIST).param("ownerId", ownerId).query(PlotQueries::row).list();
	}

	public List<PlotRow> listForFarm(long farmId, long ownerId) {
		return this.jdbc.sql(LIST_FOR_FARM)
			.param("ownerId", ownerId)
			.param("farmId", farmId)
			.query(PlotQueries::row)
			.list();
	}

	public Optional<PlotRow> find(long plotId, long ownerId) {
		return this.jdbc.sql(FIND).param("ownerId", ownerId).param("id", plotId).query(PlotQueries::row).optional();
	}

	/** Every plot of this owner, also the archived ones (ATC-025). */
	public List<OwnedPlot> listWithArchived(long ownerId) {
		return this.jdbc.sql(LIST_WITH_ARCHIVED)
			.param("ownerId", ownerId)
			.query((row, number) -> new OwnedPlot(row.getLong("id"), row.getString("name"), row.getBoolean("removed")))
			.list();
	}

	/** The district of each plot, without an owner check (ATC-034). */
	public Map<Long, Short> findDistricts(Collection<Long> plotIds) {
		Map<Long, Short> districts = new HashMap<>();
		if (!plotIds.isEmpty()) {
			this.jdbc.sql(FIND_DISTRICTS).param("plotIds", plotIds).query((row) -> {
				districts.put(row.getLong("id"), row.getShort("district_id"));
			});
		}
		return districts;
	}

	/** The unit with this code ({@code ACRE}, any case), or empty when there is none. */
	public Optional<Unit> findUnit(String code) {
		return this.jdbc.sql(FIND_UNIT)
			.param("code", code.strip())
			.query((row, number) -> new Unit(row.getShort("id"), row.getString("code"), row.getString("kind"),
					row.getBigDecimal("to_base_factor"), row.getBoolean("is_active")))
			.optional();
	}

	/**
	 * Saves a plot on a farm. The caller checks first that the farm is the owner's.
	 * @return the new ID, or empty when the farm already has a plot with this name
	 */
	public Optional<Long> insert(long farmId, String name, BigDecimal areaValue, short unitId, BigDecimal areaSqM) {
		return this.jdbc.sql(INSERT)
			.params(Map.of("farmId", farmId, "name", name, "areaValue", areaValue, "unitId", unitId, "areaSqM",
					areaSqM))
			.query(Long.class)
			.optional();
	}

	/**
	 * @return whether the plot was changed (false when it is not the owner's or archived)
	 * @throws org.springframework.dao.DuplicateKeyException when another plot on the farm
	 * has the new name
	 */
	public boolean update(long plotId, long ownerId, String name, BigDecimal areaValue, short unitId,
			BigDecimal areaSqM) {
		return this.jdbc.sql(UPDATE)
			.params(Map.of("id", plotId, "ownerId", ownerId, "name", name, "areaValue", areaValue, "unitId", unitId,
					"areaSqM", areaSqM))
			.update() == 1;
	}

	/**
	 * @return whether the plot was archived (false when it is not the owner's)
	 */
	public boolean archive(long plotId, long ownerId) {
		return this.jdbc.sql(ARCHIVE).param("id", plotId).param("ownerId", ownerId).update() == 1;
	}

	private static PlotRow row(ResultSet row, int number) throws SQLException {
		return new PlotRow(row.getLong("id"), row.getLong("farm_id"), row.getString("name"),
				row.getBigDecimal("area_value"), row.getString("area_unit_code"), row.getBigDecimal("area_sq_m"),
				row.getShort("district_id"));
	}

	/** One plot in use, with the district of its farm. */
	public record PlotRow(long id, long farmId, String name, BigDecimal areaValue, String areaUnitCode,
			BigDecimal areaSqM, short districtId) {

	}

	/** A unit of measure from the {@code units} table. */
	public record Unit(short id, String code, String kind, BigDecimal toBaseFactor, boolean active) {

	}

}
