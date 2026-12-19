package lk.agritech.connect.crops.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.crops.CropCategory;
import lk.agritech.connect.crops.CropDetails;
import lk.agritech.connect.crops.CropResponse;
import lk.agritech.connect.crops.VarietyResponse;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads and writes the crop list (ATC-098) with plain SQL. Values from the user are
 * always named parameters, never part of the SQL text (no SQL injection).
 */
@Repository
public class CropQueries {

	private static final String CROP_COLUMNS = "select id, name_en, name_si, name_ta, category, default_unit_id, "
			+ "is_active from crops ";

	private static final String VARIETY_COLUMNS = "select id, crop_id, name, name_si, name_ta, is_active "
			+ "from crop_varieties ";

	private final JdbcClient jdbc;

	CropQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public List<CropResponse> findCrops(boolean includeInactive) {
		return this.jdbc.sql(CROP_COLUMNS + "where (:includeInactive or is_active) order by name_en, id")
			.param("includeInactive", includeInactive)
			.query((row, number) -> toCrop(row))
			.list();
	}

	public Optional<CropResponse> findCrop(int cropId) {
		return this.jdbc.sql(CROP_COLUMNS + "where id = :id")
			.param("id", cropId)
			.query((row, number) -> toCrop(row))
			.optional();
	}

	/**
	 * Whether another crop already has this English name. Upper and lower case count as
	 * the same ("Carrot" and "carrot").
	 * @param exceptCropId the crop being changed, or {@code null} for a new crop
	 */
	public boolean cropNameTaken(String nameEn, Integer exceptCropId) {
		return this.jdbc.sql("""
				select exists (select 1 from crops
				               where lower(name_en) = lower(:nameEn)
				                 and (cast(:exceptId as integer) is null or id <> :exceptId))
				""").param("nameEn", nameEn).param("exceptId", exceptCropId).query(Boolean.class).single();
	}

	public int insertCrop(CropDetails details) {
		return this.jdbc.sql("""
				insert into crops (name_en, name_si, name_ta, category, default_unit_id)
				values (:nameEn, :nameSi, :nameTa, :category, :unitId)
				returning id
				""")
			.param("nameEn", details.names().nameEn())
			.param("nameSi", details.names().nameSi())
			.param("nameTa", details.names().nameTa())
			.param("category", details.category().name())
			.param("unitId", details.defaultUnitId())
			.query(Integer.class)
			.single();
	}

	/**
	 * @return how many rows changed: 0 when the crop does not exist
	 */
	public int updateCrop(int cropId, CropDetails details) {
		return this.jdbc.sql("""
				update crops
				set name_en = :nameEn, name_si = :nameSi, name_ta = :nameTa, category = :category,
				    default_unit_id = :unitId, updated_at = now()
				where id = :id
				""")
			.param("nameEn", details.names().nameEn())
			.param("nameSi", details.names().nameSi())
			.param("nameTa", details.names().nameTa())
			.param("category", details.category().name())
			.param("unitId", details.defaultUnitId())
			.param("id", cropId)
			.update();
	}

	/**
	 * @return how many rows changed: 0 when the crop does not exist
	 */
	public int setCropActive(int cropId, boolean active) {
		return this.jdbc.sql("update crops set is_active = :active, updated_at = now() where id = :id")
			.param("active", active)
			.param("id", cropId)
			.update();
	}

	public List<VarietyResponse> findVarieties(int cropId, boolean includeInactive) {
		return this.jdbc
			.sql(VARIETY_COLUMNS + "where crop_id = :cropId and (:includeInactive or is_active) order by name, id")
			.param("cropId", cropId)
			.param("includeInactive", includeInactive)
			.query((row, number) -> toVariety(row))
			.list();
	}

	public Optional<VarietyResponse> findVariety(int varietyId) {
		return this.jdbc.sql(VARIETY_COLUMNS + "where id = :id")
			.param("id", varietyId)
			.query((row, number) -> toVariety(row))
			.optional();
	}

	/**
	 * Whether the crop already has another variety with this English name (upper and
	 * lower case count as the same).
	 * @param exceptVarietyId the variety being changed, or {@code null} for a new one
	 */
	public boolean varietyNameTaken(int cropId, String name, Integer exceptVarietyId) {
		return this.jdbc.sql("""
				select exists (select 1 from crop_varieties
				               where crop_id = :cropId and lower(name) = lower(:name)
				                 and (cast(:exceptId as integer) is null or id <> :exceptId))
				""")
			.param("cropId", cropId)
			.param("name", name)
			.param("exceptId", exceptVarietyId)
			.query(Boolean.class)
			.single();
	}

	public int insertVariety(int cropId, TranslatedNames names) {
		return this.jdbc.sql("""
				insert into crop_varieties (crop_id, name, name_si, name_ta)
				values (:cropId, :name, :nameSi, :nameTa)
				returning id
				""")
			.param("cropId", cropId)
			.param("name", names.nameEn())
			.param("nameSi", names.nameSi())
			.param("nameTa", names.nameTa())
			.query(Integer.class)
			.single();
	}

	public void updateVariety(int varietyId, TranslatedNames names) {
		this.jdbc.sql("""
				update crop_varieties
				set name = :name, name_si = :nameSi, name_ta = :nameTa, updated_at = now()
				where id = :id
				""")
			.param("name", names.nameEn())
			.param("nameSi", names.nameSi())
			.param("nameTa", names.nameTa())
			.param("id", varietyId)
			.update();
	}

	/**
	 * @return how many rows changed: 0 when the variety does not exist
	 */
	public int setVarietyActive(int varietyId, boolean active) {
		return this.jdbc.sql("update crop_varieties set is_active = :active, updated_at = now() where id = :id")
			.param("active", active)
			.param("id", varietyId)
			.update();
	}

	private static CropResponse toCrop(ResultSet row) throws SQLException {
		// getObject keeps an empty unit as null (getShort would turn it into 0)
		Integer unitId = row.getObject("default_unit_id", Integer.class);
		return new CropResponse(row.getInt("id"), row.getString("name_en"), row.getString("name_si"),
				row.getString("name_ta"), CropCategory.valueOf(row.getString("category")),
				(unitId != null) ? unitId.shortValue() : null, row.getBoolean("is_active"));
	}

	private static VarietyResponse toVariety(ResultSet row) throws SQLException {
		return new VarietyResponse(row.getInt("id"), row.getInt("crop_id"), row.getString("name"),
				row.getString("name_si"), row.getString("name_ta"), row.getBoolean("is_active"));
	}

}
