package lk.agritech.connect.farms.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.farms.OwnedPlot;
import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.PlotOwner;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.farms.internal.domain.AreaMethod;
import lk.agritech.connect.farms.internal.domain.Irrigation;
import lk.agritech.connect.farms.internal.domain.LengthUnit;
import lk.agritech.connect.farms.internal.domain.PlotConditions;
import lk.agritech.connect.farms.internal.domain.SoilType;
import lk.agritech.connect.farms.internal.domain.WaterSource;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for plots, with plain SQL. Every query joins the farm and is limited to
 * one owner, so a plot of another farmer is simply not found. The exceptions are
 * {@link #findDistricts}, {@link #findLocations}, {@link #findPlaces} and
 * {@link #findOwners}, for work on the server. Archived plots are left out everywhere,
 * except in {@link #listWithArchived}.
 */
@Repository
public class PlotQueries {

	private static final String SELECT_PLOTS = """
			select p.id, p.farm_id, p.name, p.area_value, u.code as area_unit_code, p.area_sq_m, f.district_id,
			       p.length_value, p.width_value, p.length_unit, p.soil_type, p.irrigation, p.water_source,
			       st_y(p.location::geometry) as latitude, st_x(p.location::geometry) as longitude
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

	private static final String FIND_LOCATIONS = """
			select id, st_y(location::geometry) as latitude, st_x(location::geometry) as longitude
			from plots
			where id in (:plotIds) and archived_at is null and location is not null
			""";

	/** The plot itself comes first, then the plot of the farm that was added first. */
	private static final String FIND_PLACES = """
			select p.id, p.name, f.district_id, place.id as place_plot_id, place.name as place_plot_name,
			       st_y(place.location::geometry) as latitude, st_x(place.location::geometry) as longitude
			from plots p
			    join farms f on f.id = p.farm_id
			    left join lateral (
			        select other.id, other.name, other.location
			        from plots other
			        where other.farm_id = p.farm_id and other.archived_at is null and other.location is not null
			        order by (other.id = p.id) desc, other.id
			        limit 1) place on true
			where p.id in (:plotIds) and p.archived_at is null
			""";

	private static final String FIND_OWNERS = """
			select p.id, p.farm_id, f.name as farm_name, f.farmer_id
			from plots p
			    join farms f on f.id = p.farm_id
			where p.id in (:plotIds) and p.archived_at is null
			""";

	/** NULL when there is no place: these functions give NULL for a NULL number. */
	private static final String POINT = """
			st_setsrid(st_makepoint(cast(:longitude as double precision), cast(:latitude as double precision)),
			           4326)::geography""";

	private static final String FIND_UNIT = """
			select id, code, kind, to_base_factor, is_active from units where code = upper(:code)
			""";

	/** A second plot with the same name on the farm is skipped (409 in the caller). */
	private static final String INSERT = """
			insert into plots (farm_id, name, area_value, area_unit_id, area_sq_m,
			                   area_method, length_value, width_value, length_unit, location,
			                   soil_type, irrigation, water_source)
			values (:farmId, :name, :areaValue, :unitId, :areaSqM,
			        :areaMethod, :lengthValue, :widthValue, :lengthUnit, %s,
			        :soilType, :irrigation, :waterSource)
			on conflict (farm_id, (lower(name))) where archived_at is null do nothing
			returning id
			""".formatted(POINT);

	private static final String UPDATE = """
			update plots p
			set name = :name, area_value = :areaValue, area_unit_id = :unitId, area_sq_m = :areaSqM,
			    area_method = :areaMethod, length_value = :lengthValue, width_value = :widthValue,
			    length_unit = :lengthUnit, location = %s, soil_type = :soilType, irrigation = :irrigation,
			    water_source = :waterSource, updated_at = now()
			from farms f
			where p.id = :id and f.id = p.farm_id and f.farmer_id = :ownerId and p.archived_at is null
			""".formatted(POINT);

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

	/** The exact place of each plot that has one, without an owner check (ATC-031). */
	public Map<Long, PlotLocation> findLocations(Collection<Long> plotIds) {
		Map<Long, PlotLocation> locations = new HashMap<>();
		if (!plotIds.isEmpty()) {
			this.jdbc.sql(FIND_LOCATIONS).param("plotIds", plotIds).query((row) -> {
				locations.put(row.getLong("id"), location(row));
			});
		}
		return locations;
	}

	/** The place that stands for each plot, without an owner check (ATC-031). */
	public Map<Long, PlotPlace> findPlaces(Collection<Long> plotIds) {
		Map<Long, PlotPlace> places = new HashMap<>();
		if (!plotIds.isEmpty()) {
			this.jdbc.sql(FIND_PLACES).param("plotIds", plotIds).query((row) -> {
				places.put(row.getLong("id"),
						new PlotPlace(row.getLong("id"), row.getString("name"), row.getShort("district_id"),
								location(row), row.getObject("place_plot_id", Long.class),
								row.getString("place_plot_name")));
			});
		}
		return places;
	}

	/** The farm and the farmer of each plot, for background jobs (ATC-038). */
	public Map<Long, PlotOwner> findOwners(Collection<Long> plotIds) {
		Map<Long, PlotOwner> owners = new HashMap<>();
		if (!plotIds.isEmpty()) {
			this.jdbc.sql(FIND_OWNERS).param("plotIds", plotIds).query((row) -> {
				owners.put(row.getLong("id"), new PlotOwner(row.getLong("id"), row.getLong("farm_id"),
						row.getString("farm_name"), row.getLong("farmer_id")));
			});
		}
		return owners;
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
	public Optional<Long> insert(long farmId, PlotValues values) {
		return withValues(this.jdbc.sql(INSERT), values).param("farmId", farmId).query(Long.class).optional();
	}

	/**
	 * @return whether the plot was changed (false when it is not the owner's or archived)
	 * @throws org.springframework.dao.DuplicateKeyException when another plot on the farm
	 * has the new name
	 */
	public boolean update(long plotId, long ownerId, PlotValues values) {
		return withValues(this.jdbc.sql(UPDATE), values).param("id", plotId).param("ownerId", ownerId).update() == 1;
	}

	private static JdbcClient.StatementSpec withValues(JdbcClient.StatementSpec statement, PlotValues values) {
		PlotLocation location = values.location();
		Rectangle rectangle = values.rectangle();
		AreaMethod method = (rectangle != null) ? AreaMethod.LENGTH_WIDTH : AreaMethod.ENTERED;
		return statement.param("name", values.name())
			.param("areaValue", values.areaValue())
			.param("unitId", values.unitId())
			.param("areaSqM", values.areaSqM())
			.param("areaMethod", method.name())
			.param("lengthValue", (rectangle != null) ? rectangle.length() : null, Types.NUMERIC)
			.param("widthValue", (rectangle != null) ? rectangle.width() : null, Types.NUMERIC)
			.param("lengthUnit", (rectangle != null) ? rectangle.unit().name() : null, Types.VARCHAR)
			.param("latitude", (location != null) ? location.latitude() : null, Types.NUMERIC)
			.param("longitude", (location != null) ? location.longitude() : null, Types.NUMERIC)
			.param("soilType", name(values.conditions().soilType()), Types.VARCHAR)
			.param("irrigation", name(values.conditions().irrigation()), Types.VARCHAR)
			.param("waterSource", name(values.conditions().waterSource()), Types.VARCHAR);
	}

	private static String name(Enum<?> code) {
		return (code != null) ? code.name() : null;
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
				row.getShort("district_id"), rectangle(row), location(row), conditions(row));
	}

	private static PlotConditions conditions(ResultSet row) throws SQLException {
		String soil = row.getString("soil_type");
		String irrigation = row.getString("irrigation");
		String source = row.getString("water_source");
		return new PlotConditions((soil != null) ? SoilType.valueOf(soil) : null,
				(irrigation != null) ? Irrigation.valueOf(irrigation) : null,
				(source != null) ? WaterSource.valueOf(source) : null);
	}

	private static Rectangle rectangle(ResultSet row) throws SQLException {
		String unit = row.getString("length_unit");
		return (unit != null) ? new Rectangle(row.getBigDecimal("length_value"), row.getBigDecimal("width_value"),
				LengthUnit.valueOf(unit)) : null;
	}

	private static PlotLocation location(ResultSet row) throws SQLException {
		BigDecimal latitude = row.getBigDecimal("latitude");
		return (latitude != null) ? PlotLocation.of(latitude, row.getBigDecimal("longitude")) : null;
	}

	/**
	 * What is saved for a plot.
	 *
	 * @param rectangle the length and width the area was calculated from, or null when it
	 * was entered
	 * @param location the place, or null
	 * @param conditions the soil and water; never null, but each part may be
	 */
	public record PlotValues(String name, BigDecimal areaValue, short unitId, BigDecimal areaSqM, Rectangle rectangle,
			PlotLocation location, PlotConditions conditions) {

	}

	/** A length and a width as entered (ATC-012). */
	public record Rectangle(BigDecimal length, BigDecimal width, LengthUnit unit) {

	}

	/**
	 * One plot in use, with the district of its farm. The length and width, and the
	 * location, are null when not given.
	 */
	public record PlotRow(long id, long farmId, String name, BigDecimal areaValue, String areaUnitCode,
			BigDecimal areaSqM, short districtId, Rectangle rectangle, PlotLocation location,
			PlotConditions conditions) {

	}

	/** A unit of measure from the {@code units} table. */
	public record Unit(short id, String code, String kind, BigDecimal toBaseFactor, boolean active) {

	}

}
