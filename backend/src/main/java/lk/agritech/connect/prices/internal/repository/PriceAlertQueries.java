package lk.agritech.connect.prices.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.prices.internal.domain.AlertDirection;
import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.domain.PriceTarget;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.ReportedPrices;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for price alerts (ATC-052), with plain SQL. Every query for a request is
 * limited to one farmer, so an alert of someone else is simply not found.
 * <p>
 * Crops and units belong to other modules. Their tables are only read, as in
 * {@link MarketPriceQueries}.
 */
@Repository
public class PriceAlertQueries {

	private static final String SELECT_ALERTS = """
			select pa.id, pa.crop_id, c.name_en as crop_name_en, c.name_si as crop_name_si, c.name_ta as crop_name_ta,
			       pa.market_id, m.name as market_name, m.district_id, pa.price_type, u.code as unit_code,
			       u.name_en as unit_name_en, u.name_si as unit_name_si, u.name_ta as unit_name_ta, pa.direction,
			       pa.target_price_lkr, pa.is_active, pa.last_triggered_at
			from price_alerts pa
			    join crops c on c.id = pa.crop_id
			    left join markets m on m.id = pa.market_id
			    join units u on u.id = pa.unit_id
			where pa.user_id = :userId
			""";

	/** The active ones, the newest first. Then the reached ones, the last one first. */
	private static final String LIST = SELECT_ALERTS + """
			order by pa.is_active desc, case when pa.is_active then null else pa.last_triggered_at end desc nulls last,
			         pa.id desc
			limit :limit
			""";

	private static final String FIND = SELECT_ALERTS + "and pa.id = :id";

	/** A second tap waits here until the first one is saved. */
	private static final String LOCK = "select id from price_alerts where id = :id and user_id = :userId for update";

	private static final String COUNT_ACTIVE = "select count(*) from price_alerts where user_id = :userId and is_active";

	private static final String INSERT = """
			insert into price_alerts (user_id, crop_id, market_id, price_type, unit_id, direction, target_price_lkr)
			values (:userId, :cropId, :marketId, :priceType, :unitId, :direction, :target)
			returning id
			""";

	private static final String SWITCH_ON = """
			update price_alerts
			set direction = :direction, target_price_lkr = :target, is_active = true, updated_at = now()
			where id = :id
			""";

	private static final String DELETE = "delete from price_alerts where id = :id and user_id = :userId";

	private static final String CROP_IS_ACTIVE = "select exists (select 1 from crops where id = :id and is_active)";

	private static final String MARKET_EXISTS = "select exists (select 1 from markets where id = :id)";

	private static final String SELECT_ACTIVE_UNIT = "select id, code, kind from units where id = :id and is_active";

	/**
	 * Active alerts of all farmers and the saved prices they wait for. Only the check may
	 * use it.
	 * <p>
	 * An alert that was reached before and is on again skips the prices from before that
	 * time, so the same price is never told twice, also when a check runs again.
	 */
	private static final String SELECT_MATCHES = """
			select pa.id, pa.user_id, pa.direction, pa.target_price_lkr, mp.price_min_lkr, mp.price_max_lkr,
			       mp.price_avg_lkr, mp.report_date, m.name as market_name, cv.name as variety_name,
			       c.name_en as crop_name_en, c.name_si as crop_name_si, c.name_ta as crop_name_ta,
			       u.name_en as unit_name_en, u.name_si as unit_name_si, u.name_ta as unit_name_ta
			from market_prices mp
			    join price_alerts pa on pa.crop_id = mp.crop_id and pa.price_type = mp.price_type
			        and pa.unit_id = mp.unit_id and (pa.market_id is null or pa.market_id = mp.market_id)
			    join markets m on m.id = mp.market_id
			    join crops c on c.id = mp.crop_id
			    left join crop_varieties cv on cv.id = mp.variety_id
			    join units u on u.id = mp.unit_id
			where pa.is_active
			  and mp.report_date >= :oldestReport
			  and (pa.last_triggered_at is null or mp.updated_at > pa.last_triggered_at)
			""";

	private static final String ORDER_MATCHES = " order by pa.id, m.name, mp.id";

	private static final String MATCHES_OF_IMPORT = SELECT_MATCHES + "and mp.import_id = :importId" + ORDER_MATCHES;

	private static final String MATCHES_OF_PRICE = SELECT_MATCHES + "and mp.id = :priceId" + ORDER_MATCHES;

	/**
	 * The database clock also sets {@code market_prices.updated_at}, so
	 * {@link #SELECT_MATCHES} can compare the two.
	 */
	private static final String SWITCH_OFF = """
			update price_alerts
			set is_active = false, last_triggered_at = now(), updated_at = now()
			where id = :id and is_active
			returning last_triggered_at
			""";

	private final JdbcClient jdbc;

	PriceAlertQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** My alerts: the active ones, then the ones that were reached last. */
	public List<PriceAlertRow> list(long userId, int limit) {
		return this.jdbc.sql(LIST)
			.param("userId", userId)
			.param("limit", limit)
			.query(PriceAlertQueries::alertRow)
			.list();
	}

	public Optional<PriceAlertRow> find(long alertId, long userId) {
		return this.jdbc.sql(FIND)
			.param("id", alertId)
			.param("userId", userId)
			.query(PriceAlertQueries::alertRow)
			.optional();
	}

	/** Reads the alert and keeps others from changing it until the transaction ends. */
	public Optional<PriceAlertRow> findForChange(long alertId, long userId) {
		boolean locked = this.jdbc.sql(LOCK)
			.param("id", alertId)
			.param("userId", userId)
			.query(Long.class)
			.optional()
			.isPresent();
		return locked ? find(alertId, userId) : Optional.empty();
	}

	public int countActive(long userId) {
		return this.jdbc.sql(COUNT_ACTIVE).param("userId", userId).query(Integer.class).single();
	}

	/**
	 * @return the ID of the new active alert
	 * @throws org.springframework.dao.DuplicateKeyException when the farmer already has
	 * an active alert for the same prices and direction
	 */
	public long insert(long userId, NewAlert alert) {
		return this.jdbc.sql(INSERT)
			.param("userId", userId)
			.param("cropId", alert.cropId())
			.param("marketId", alert.marketId(), Types.INTEGER)
			.param("priceType", alert.priceType().name())
			.param("unitId", alert.unitId())
			.param("direction", alert.target().direction().name())
			.param("target", alert.target().price())
			.query(Long.class)
			.single();
	}

	/**
	 * Saves the target and switches the alert on.
	 * @throws org.springframework.dao.DuplicateKeyException when the farmer already has
	 * another active alert for the same prices and direction
	 */
	public void switchOn(long alertId, PriceTarget target) {
		this.jdbc.sql(SWITCH_ON)
			.param("id", alertId)
			.param("direction", target.direction().name())
			.param("target", target.price())
			.update();
	}

	/**
	 * @return false when this farmer has no such alert
	 */
	public boolean delete(long alertId, long userId) {
		return this.jdbc.sql(DELETE).param("id", alertId).param("userId", userId).update() > 0;
	}

	/** Whether a new alert may use this crop: it exists and is active (ATC-098). */
	public boolean cropIsActive(int cropId) {
		return this.jdbc.sql(CROP_IS_ACTIVE).param("id", cropId).query(Boolean.class).single();
	}

	public boolean marketExists(int marketId) {
		return this.jdbc.sql(MARKET_EXISTS).param("id", marketId).query(Boolean.class).single();
	}

	/** The unit, or empty when it does not exist or was deactivated (ATC-098). */
	public Optional<PriceLookup.Unit> findActiveUnit(short unitId) {
		return this.jdbc.sql(SELECT_ACTIVE_UNIT)
			.param("id", unitId)
			.query((row, number) -> new PriceLookup.Unit(row.getShort("id"), row.getString("code"),
					row.getString("kind")))
			.optional();
	}

	/**
	 * The active alerts that wait for a price of this import, once for each such price.
	 * @param oldestReport reports before this date are too old to tell anyone about
	 */
	public List<AlertMatch> findMatchesOfImport(long importId, LocalDate oldestReport) {
		return this.jdbc.sql(MATCHES_OF_IMPORT)
			.param("importId", importId)
			.param("oldestReport", oldestReport)
			.query(PriceAlertQueries::match)
			.list();
	}

	/** The active alerts that wait for this one price. */
	public List<AlertMatch> findMatchesOfPrice(long priceId, LocalDate oldestReport) {
		return this.jdbc.sql(MATCHES_OF_PRICE)
			.param("priceId", priceId)
			.param("oldestReport", oldestReport)
			.query(PriceAlertQueries::match)
			.list();
	}

	/**
	 * Marks an alert as reached and switches it off.
	 * @return when it was reached, or empty when it was already off or is gone
	 */
	public Optional<Instant> switchOff(long alertId) {
		return this.jdbc.sql(SWITCH_OFF)
			.param("id", alertId)
			.query((row, number) -> row.getObject("last_triggered_at", OffsetDateTime.class).toInstant())
			.optional();
	}

	private static PriceAlertRow alertRow(ResultSet row, int number) throws SQLException {
		OffsetDateTime reachedAt = row.getObject("last_triggered_at", OffsetDateTime.class);
		// getObject keeps "any market" as null (getInt would turn it into 0)
		Integer marketId = row.getObject("market_id", Integer.class);
		Market market = (marketId != null)
				? new Market(marketId, row.getString("market_name"), row.getShort("district_id")) : null;
		return new PriceAlertRow(row.getLong("id"), row.getInt("crop_id"), names(row, "crop"), market,
				PriceType.valueOf(row.getString("price_type")), row.getString("unit_code"), names(row, "unit"),
				target(row), row.getBoolean("is_active"), (reachedAt != null) ? reachedAt.toInstant() : null);
	}

	private static AlertMatch match(ResultSet row, int number) throws SQLException {
		return new AlertMatch(row.getLong("id"), row.getLong("user_id"), target(row),
				new ReportedPrices(row.getBigDecimal("price_min_lkr"), row.getBigDecimal("price_max_lkr"),
						row.getBigDecimal("price_avg_lkr")),
				row.getObject("report_date", LocalDate.class), row.getString("market_name"), names(row, "crop"),
				row.getString("variety_name"), names(row, "unit"));
	}

	private static PriceTarget target(ResultSet row) throws SQLException {
		BigDecimal price = row.getBigDecimal("target_price_lkr");
		return new PriceTarget(AlertDirection.valueOf(row.getString("direction")), price);
	}

	private static TranslatedNames names(ResultSet row, String what) throws SQLException {
		return new TranslatedNames(row.getString(what + "_name_en"), row.getString(what + "_name_si"),
				row.getString(what + "_name_ta"));
	}

	/**
	 * What a farmer wants to be told about.
	 *
	 * @param marketId {@code null} for any market
	 */
	public record NewAlert(int cropId, Integer marketId, PriceType priceType, short unitId, PriceTarget target) {

	}

	/** The market of an alert. */
	public record Market(int id, String name, short districtId) {

	}

	/**
	 * A saved alert, with the names the screen shows.
	 *
	 * @param market {@code null} for any market
	 * @param reachedAt when it was reached the last time, or {@code null}
	 */
	public record PriceAlertRow(long id, int cropId, TranslatedNames crop, Market market, PriceType priceType,
			String unitCode, TranslatedNames unit, PriceTarget target, boolean active, Instant reachedAt) {

	}

	/**
	 * An active alert and one saved price it waits for. The price may not reach it.
	 *
	 * @param variety {@code null} when the report gives none
	 */
	public record AlertMatch(long alertId, long userId, PriceTarget target, ReportedPrices reported,
			LocalDate reportDate, String marketName, TranslatedNames crop, String variety, TranslatedNames unit) {

	}

}
