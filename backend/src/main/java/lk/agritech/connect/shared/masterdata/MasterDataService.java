package lk.agritech.connect.shared.masterdata;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The district and unit lists (ATC-098), used by every module.
 * <p>
 * Only names and the active flag can change. IDs, unit codes, kinds and factors stay
 * fixed, because other tables store them. Rows are never deleted: a deactivated item is
 * left out of new forms, but old records still show it.
 * <p>
 * Permissions are checked by the controllers that call this service.
 */
@Service
@Transactional(readOnly = true)
public class MasterDataService {

	private static final String SELECT_DISTRICTS = """
			select id, name_en, name_si, name_ta, province, is_active
			from districts
			where (:includeInactive or is_active)
			order by id
			""";

	private static final String SELECT_UNITS = """
			select id, code, kind, to_base_factor, name_en, name_si, name_ta, is_active
			from units
			where (:includeInactive or is_active)
			order by kind, id
			""";

	private final JdbcClient jdbc;

	public MasterDataService(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Districts in their fixed order.
	 * @param includeInactive {@code true} for the admin list, {@code false} for forms
	 */
	public List<DistrictResponse> listDistricts(boolean includeInactive) {
		return this.jdbc.sql(SELECT_DISTRICTS)
			.param("includeInactive", includeInactive)
			.query((row, number) -> toDistrict(row))
			.list();
	}

	/**
	 * The names of one district, also of a deactivated one: old records still show it.
	 * @param id a district that a record points to
	 */
	public TranslatedNames districtNames(short id) {
		DistrictResponse district = findDistrict(id);
		return new TranslatedNames(district.nameEn(), district.nameSi(), district.nameTa());
	}

	/**
	 * Units, grouped by kind (area, weight, volume, count).
	 * @param includeInactive {@code true} for the admin list, {@code false} for forms
	 */
	public List<UnitResponse> listUnits(boolean includeInactive) {
		return this.jdbc.sql(SELECT_UNITS)
			.param("includeInactive", includeInactive)
			.query((row, number) -> toUnit(row))
			.list();
	}

	/**
	 * Whether a unit exists and may be used in a new record.
	 */
	public boolean isActiveUnit(short unitId) {
		return this.jdbc.sql("select exists (select 1 from units where id = :id and is_active)")
			.param("id", unitId)
			.query(Boolean.class)
			.single();
	}

	/**
	 * Changes the names of a district.
	 * @throws NotFoundException when the district does not exist
	 * @throws ConflictException when another district has the same English name
	 */
	@Transactional
	public DistrictResponse renameDistrict(short id, TranslatedNames names) {
		try {
			int changed = this.jdbc
				.sql("update districts set name_en = :nameEn, name_si = :nameSi, name_ta = :nameTa where id = :id")
				.param("nameEn", names.nameEn())
				.param("nameSi", names.nameSi())
				.param("nameTa", names.nameTa())
				.param("id", id)
				.update();
			if (changed == 0) {
				throw new NotFoundException("District");
			}
		}
		catch (DuplicateKeyException ex) {
			throw new ConflictException("Another district already has this English name.");
		}
		return findDistrict(id);
	}

	/**
	 * Activates or deactivates a district.
	 * @throws NotFoundException when the district does not exist
	 */
	@Transactional
	public DistrictResponse setDistrictActive(short id, boolean active) {
		int changed = this.jdbc.sql("update districts set is_active = :active where id = :id")
			.param("active", active)
			.param("id", id)
			.update();
		if (changed == 0) {
			throw new NotFoundException("District");
		}
		return findDistrict(id);
	}

	/**
	 * Changes the names of a unit. Its code, kind and factor stay the same.
	 * @throws NotFoundException when the unit does not exist
	 */
	@Transactional
	public UnitResponse renameUnit(short id, TranslatedNames names) {
		int changed = this.jdbc.sql("""
				update units set name_en = :nameEn, name_si = :nameSi, name_ta = :nameTa, updated_at = now()
				where id = :id
				""")
			.param("nameEn", names.nameEn())
			.param("nameSi", names.nameSi())
			.param("nameTa", names.nameTa())
			.param("id", id)
			.update();
		if (changed == 0) {
			throw new NotFoundException("Unit");
		}
		return findUnit(id);
	}

	/**
	 * Activates or deactivates a unit.
	 * @throws NotFoundException when the unit does not exist
	 */
	@Transactional
	public UnitResponse setUnitActive(short id, boolean active) {
		int changed = this.jdbc.sql("update units set is_active = :active, updated_at = now() where id = :id")
			.param("active", active)
			.param("id", id)
			.update();
		if (changed == 0) {
			throw new NotFoundException("Unit");
		}
		return findUnit(id);
	}

	private DistrictResponse findDistrict(short id) {
		return this.jdbc.sql("select id, name_en, name_si, name_ta, province, is_active from districts where id = :id")
			.param("id", id)
			.query((row, number) -> toDistrict(row))
			.single();
	}

	private UnitResponse findUnit(short id) {
		return this.jdbc.sql("""
				select id, code, kind, to_base_factor, name_en, name_si, name_ta, is_active
				from units where id = :id
				""").param("id", id).query((row, number) -> toUnit(row)).single();
	}

	private static DistrictResponse toDistrict(ResultSet row) throws SQLException {
		return new DistrictResponse(row.getShort("id"), row.getString("name_en"), row.getString("name_si"),
				row.getString("name_ta"), row.getString("province"), row.getBoolean("is_active"));
	}

	private static UnitResponse toUnit(ResultSet row) throws SQLException {
		return new UnitResponse(row.getShort("id"), row.getString("code"), row.getString("kind"),
				row.getBigDecimal("to_base_factor"), row.getString("name_en"), row.getString("name_si"),
				row.getString("name_ta"), row.getBoolean("is_active"));
	}

}
