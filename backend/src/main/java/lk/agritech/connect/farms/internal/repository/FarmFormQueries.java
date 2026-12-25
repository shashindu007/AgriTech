package lk.agritech.connect.farms.internal.repository;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The lists the farm and plot forms offer: districts and land area units, with the flag
 * an administrator sets to stop offering one (ATC-098). Old records still show the name
 * of a deactivated item, so every row is listed. Read-only. When the shared master-list
 * endpoints (ATC-098) are merged, the website can use those instead and this class can
 * go.
 */
@Repository
public class FarmFormQueries {

	private static final String DISTRICTS = """
			select id, name_en, name_si, name_ta, is_active from districts order by id
			""";

	private static final String AREA_UNITS = """
			select code, name_en, name_si, name_ta, to_base_factor, is_active from units where kind = 'AREA' order by id
			""";

	private final JdbcClient jdbc;

	FarmFormQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public List<District> districts() {
		return this.jdbc.sql(DISTRICTS)
			.query((row, number) -> new District(row.getShort("id"), row.getString("name_en"), row.getString("name_si"),
					row.getString("name_ta"), row.getBoolean("is_active")))
			.list();
	}

	public List<AreaUnit> areaUnits() {
		return this.jdbc.sql(AREA_UNITS)
			.query((row, number) -> new AreaUnit(row.getString("code"), row.getString("name_en"),
					row.getString("name_si"), row.getString("name_ta"), row.getBigDecimal("to_base_factor"),
					row.getBoolean("is_active")))
			.list();
	}

	/** A district; {@code nameTa} is null until the Tamil name is checked. */
	public record District(short id, String nameEn, String nameSi, String nameTa, boolean active) {

	}

	/**
	 * A land area unit; {@code nameTa} is null until the Tamil name is checked.
	 *
	 * @param toSquareMetres how many square metres one of this unit is
	 */
	public record AreaUnit(String code, String nameEn, String nameSi, String nameTa, BigDecimal toSquareMetres,
			boolean active) {

	}

}
