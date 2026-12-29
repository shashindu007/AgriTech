package lk.agritech.connect.crops.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;

import lk.agritech.connect.crops.CropYield;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Adds up the harvests of crop cycles (ATC-029), with plain SQL. */
@Repository
public class YieldQueries {

	/**
	 * Goes through the base unit of the kind, so 2 tonnes are 2000 kg. A harvest in
	 * another kind of unit is only counted.
	 */
	private static final String FIND_ON_PLOTS = """
			select c.id, c.planned_quantity, pu.name_en, pu.name_si, pu.name_ta,
			       count(h.id) as harvests,
			       count(h.id) filter (where hu.kind <> pu.kind) as other_unit,
			       round(coalesce(sum(h.quantity * hu.to_base_factor)
			                      filter (where hu.kind = pu.kind), 0) / pu.to_base_factor, 3) as harvested,
			       round(coalesce(sum(h.loss_quantity * hu.to_base_factor)
			                      filter (where hu.kind = pu.kind), 0) / pu.to_base_factor, 3) as lost
			from crop_cycles c
			    left join units pu on pu.id = c.planned_unit_id
			    left join harvests h on h.crop_cycle_id = c.id
			    left join units hu on hu.id = h.unit_id
			where c.plot_id in (:plotIds)
			group by c.id, pu.id
			""";

	private final JdbcClient jdbc;

	YieldQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public List<CropYield> findOnPlots(Collection<Long> plotIds) {
		if (plotIds.isEmpty()) {
			return List.of();
		}
		return this.jdbc.sql(FIND_ON_PLOTS).param("plotIds", plotIds).query(YieldQueries::row).list();
	}

	private static CropYield row(ResultSet row, int number) throws SQLException {
		String unit = row.getString("name_en");
		return new CropYield(row.getLong("id"), row.getBigDecimal("planned_quantity"),
				(unit != null) ? new TranslatedNames(unit, row.getString("name_si"), row.getString("name_ta")) : null,
				row.getInt("harvests"), row.getInt("other_unit"), row.getBigDecimal("harvested"),
				row.getBigDecimal("lost"));
	}

}
