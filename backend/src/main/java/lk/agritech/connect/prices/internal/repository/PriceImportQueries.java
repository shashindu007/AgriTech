package lk.agritech.connect.prices.internal.repository;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import lk.agritech.connect.prices.internal.domain.ImportMethod;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.NewPrice;
import lk.agritech.connect.prices.internal.domain.PriceKey;
import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.domain.PriceType;

import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for the admin price upload (ATC-051), with plain SQL.
 * <p>
 * Crops, varieties and units belong to other modules. The prices module only reads their
 * tables in SQL, as {@link MarketPriceQueries} does, and never uses their Java code.
 * Values from the file are always parameters, never part of the SQL text (SQL injection).
 * <p>
 * A new price can only use active crops, varieties and units: the ones an administrator
 * deactivated (ATC-098) are neither offered nor accepted.
 */
@Repository
public class PriceImportQueries {

	private static final String SELECT_SOURCE_ID = "select id from price_sources where code = :code";

	private static final String SELECT_CROPS = "select id, name_en from crops where is_active";

	private static final String SELECT_VARIETIES = "select id, crop_id, name from crop_varieties where is_active";

	private static final String SELECT_MARKETS = "select id, name from markets";

	private static final String SELECT_UNITS = "select id, code, name_en, kind from units where is_active";

	private static final String SELECT_SAVED_KEYS = """
			select crop_id, variety_id, market_id, price_type
			from market_prices
			where source_id = :sourceId and report_date = :reportDate
			""";

	private static final String INSERT_IMPORT = """
			insert into price_imports (source_id, report_date, method, status, imported_by)
			values (:sourceId, :reportDate, :method, 'RUNNING', :importedBy)
			returning id
			""";

	/**
	 * A price that another upload saved a moment ago is skipped by the unique key instead
	 * of failing the whole import. The caller then reports that row as already saved.
	 */
	private static final String INSERT_PRICE = """
			insert into market_prices (crop_id, variety_id, market_id, source_id, import_id, price_type, unit_id,
			                           price_min_lkr, price_max_lkr, price_avg_lkr, report_date)
			values (:cropId, :varietyId, :marketId, :sourceId, :importId, :priceType, :unitId,
			        :min, :max, :avg, :reportDate)
			on conflict on constraint market_prices_report_uk do nothing
			returning id
			""";

	private static final String FINISH_IMPORT = """
			update price_imports
			set status = :status, rows_imported = :imported, rows_rejected = :rejected, error_message = :errorMessage,
			    finished_at = now(), updated_at = now()
			where id = :id
			""";

	private static final String SELECT_FORM_SOURCES = "select code, name from price_sources order by id";

	private static final String SELECT_FORM_CROPS = "select id, name_en, name_si, name_ta from crops "
			+ "where is_active order by name_en, id";

	private static final String SELECT_FORM_VARIETIES = "select crop_id, name from crop_varieties "
			+ "where is_active order by name, id";

	private static final String SELECT_FORM_MARKETS = "select id, name, district_id from markets order by name, id";

	/**
	 * Area units are left out: a price per acre makes no sense
	 * ({@code PriceLookup.Unit}).
	 */
	private static final String SELECT_FORM_UNITS = "select code, name_en, name_si, name_ta from units "
			+ "where is_active and kind <> 'AREA' order by id";

	private final JdbcClient jdbc;

	PriceImportQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The ID of the price source with this code, for example {@code HARTI}. */
	public Optional<Short> findSourceId(String code) {
		return this.jdbc.sql(SELECT_SOURCE_ID).param("code", code).query(Short.class).optional();
	}

	/**
	 * Everything a file of this report is checked against. The lists are small (crops,
	 * markets and units of one country), so they are read once for the whole file.
	 */
	public PriceLookup loadLookup(short sourceId, LocalDate reportDate) {
		Map<String, Integer> crops = new HashMap<>();
		this.jdbc.sql(SELECT_CROPS)
			.query((RowCallbackHandler) (row) -> crops.put(PriceLookup.normal(row.getString("name_en")),
					row.getInt("id")));

		Map<Integer, Map<String, Integer>> varieties = new HashMap<>();
		this.jdbc.sql(SELECT_VARIETIES)
			.query((RowCallbackHandler) (row) -> varieties
				.computeIfAbsent(row.getInt("crop_id"), (cropId) -> new HashMap<>())
				.put(PriceLookup.normal(row.getString("name")), row.getInt("id")));

		Map<String, Integer> markets = new HashMap<>();
		this.jdbc.sql(SELECT_MARKETS)
			.query((RowCallbackHandler) (row) -> markets.put(PriceLookup.normal(row.getString("name")),
					row.getInt("id")));

		// A unit can be written by its code (KG) or its English name (Kilogram)
		Map<String, PriceLookup.Unit> units = new HashMap<>();
		this.jdbc.sql(SELECT_UNITS).query((RowCallbackHandler) (row) -> {
			PriceLookup.Unit unit = new PriceLookup.Unit(row.getShort("id"), row.getString("code"),
					row.getString("kind"));
			units.put(PriceLookup.normal(row.getString("name_en")), unit);
			units.put(PriceLookup.normal(unit.code()), unit);
		});

		Set<PriceKey> saved = new HashSet<>();
		this.jdbc.sql(SELECT_SAVED_KEYS)
			.param("sourceId", sourceId)
			.param("reportDate", reportDate)
			.query((RowCallbackHandler) (row) -> saved
				.add(new PriceKey(row.getInt("crop_id"), row.getObject("variety_id", Integer.class),
						row.getInt("market_id"), PriceType.valueOf(row.getString("price_type")))));

		return new PriceLookup(crops, varieties, markets, units, saved);
	}

	/**
	 * Every source, active crop (with its active varieties), market and active price
	 * unit, for the drop-downs of the admin price form. Not only the ones with prices, as
	 * the price filters are.
	 */
	public FormLists loadFormLists() {
		List<SourceOption> sources = this.jdbc.sql(SELECT_FORM_SOURCES)
			.query((row, number) -> new SourceOption(row.getString("code"), row.getString("name")))
			.list();

		Map<Integer, List<String>> varieties = new HashMap<>();
		this.jdbc.sql(SELECT_FORM_VARIETIES)
			.query((RowCallbackHandler) (row) -> varieties
				.computeIfAbsent(row.getInt("crop_id"), (cropId) -> new ArrayList<>())
				.add(row.getString("name")));
		List<CropOption> crops = this.jdbc.sql(SELECT_FORM_CROPS)
			.query((row, number) -> new CropOption(row.getInt("id"), row.getString("name_en"), row.getString("name_si"),
					row.getString("name_ta"), List.copyOf(varieties.getOrDefault(row.getInt("id"), List.of()))))
			.list();

		List<MarketOption> markets = this.jdbc.sql(SELECT_FORM_MARKETS)
			.query((row, number) -> new MarketOption(row.getInt("id"), row.getString("name"),
					row.getShort("district_id")))
			.list();

		List<UnitOption> units = this.jdbc.sql(SELECT_FORM_UNITS)
			.query((row, number) -> new UnitOption(row.getString("code"), row.getString("name_en"),
					row.getString("name_si"), row.getString("name_ta")))
			.list();

		return new FormLists(sources, crops, markets, units);
	}

	/** Starts an import (an uploaded file or a typed price) and returns its ID. */
	public long startImport(short sourceId, LocalDate reportDate, ImportMethod method, Long importedBy) {
		Map<String, Object> params = new HashMap<>();
		params.put("sourceId", sourceId);
		params.put("reportDate", reportDate);
		params.put("method", method.name());
		params.put("importedBy", importedBy);
		return this.jdbc.sql(INSERT_IMPORT).params(params).query(Long.class).single();
	}

	/**
	 * Saves one price of the import.
	 * @return the ID of the new price, or empty when the same price was already saved for
	 * this report
	 */
	public Optional<Long> insertPrice(NewPrice price, long importId, short sourceId, LocalDate reportDate) {
		// HashMap, because Map.of does not allow null values (variety and prices can be
		// empty)
		Map<String, Object> params = new HashMap<>();
		params.put("cropId", price.cropId());
		params.put("varietyId", price.varietyId());
		params.put("marketId", price.marketId());
		params.put("sourceId", sourceId);
		params.put("importId", importId);
		params.put("priceType", price.priceType().name());
		params.put("unitId", price.unitId());
		params.put("min", price.minLkr());
		params.put("max", price.maxLkr());
		params.put("avg", price.avgLkr());
		params.put("reportDate", reportDate);
		return this.jdbc.sql(INSERT_PRICE).params(params).query(Long.class).optional();
	}

	/** Records how the import ended. */
	public void finishImport(long id, ImportStatus status, int imported, int rejected, String errorMessage) {
		Map<String, Object> params = new HashMap<>();
		params.put("id", id);
		params.put("status", status.name());
		params.put("imported", imported);
		params.put("rejected", rejected);
		params.put("errorMessage", errorMessage);
		this.jdbc.sql(FINISH_IMPORT).params(params).update();
	}

	/** The lists for the admin price form. */
	public record FormLists(List<SourceOption> sources, List<CropOption> crops, List<MarketOption> markets,
			List<UnitOption> units) {

	}

	/** A price source, for example HARTI. */
	public record SourceOption(String code, String name) {

	}

	/** A crop and the names of its varieties. */
	public record CropOption(int id, String nameEn, String nameSi, String nameTa, List<String> varieties) {

	}

	/** A market where prices are reported. */
	public record MarketOption(int id, String name, short districtId) {

	}

	/** A unit a price can be given in. */
	public record UnitOption(String code, String nameEn, String nameSi, String nameTa) {

	}

}
