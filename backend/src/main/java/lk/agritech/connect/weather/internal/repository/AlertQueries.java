package lk.agritech.connect.weather.internal.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.weather.internal.domain.AlertCondition;
import lk.agritech.connect.weather.internal.domain.AlertRule;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saves and reads weather alerts (ATC-034) with plain SQL. The SQL text is fixed and
 * every value is a named parameter.
 */
@Repository
public class AlertQueries {

	private static final String SELECT_RULES = """
			select id, crop_id, crop_stage, condition, threshold_value
			from weather_alert_rules
			where is_active
			order by id
			""";

	/**
	 * One alert per crop, rule and day: a second run updates the same row. A dismissed
	 * alert stays dismissed.
	 */
	private static final String RAISE = """
			insert into weather_alerts (plot_id, crop_cycle_id, rule_id, forecast_date, forecast_value,
			    forecast_fetched_at)
			select crop.plot_id, crop.cycle_id, :ruleId, :date, :value, :fetchedAt
			from unnest(cast(:plotIds as bigint[]), cast(:cycleIds as bigint[])) as crop (plot_id, cycle_id)
			on conflict (crop_cycle_id, rule_id, forecast_date) do update
			set forecast_value = excluded.forecast_value,
			    forecast_fetched_at = excluded.forecast_fetched_at,
			    withdrawn_at = null,
			    updated_at = now()
			""";

	private static final String WITHDRAW = """
			update weather_alerts
			set withdrawn_at = now(), updated_at = now()
			where rule_id = :ruleId
			  and crop_cycle_id = any (cast(:cycleIds as bigint[]))
			  and withdrawn_at is null
			""";

	private static final String WITHDRAW_DAY = WITHDRAW + "and forecast_date = :date";

	private static final String WITHDRAW_FROM = WITHDRAW + "and forecast_date >= :date";

	/** The alerts to show, by day. A rule that was switched off shows nothing. */
	private static final String SELECT_OPEN = """
			select a.id, a.plot_id, a.crop_cycle_id, a.rule_id, a.forecast_date, a.forecast_value,
			       a.forecast_fetched_at, r.condition, r.message_en, r.message_si, r.message_ta
			from weather_alerts a
			    join weather_alert_rules r on r.id = a.rule_id
			where a.forecast_date >= :today
			  and a.withdrawn_at is null
			  and a.dismissed_at is null
			  and r.is_active
			""";

	private static final String BY_DAY = "order by a.forecast_date, a.rule_id, a.id";

	private static final String SELECT_OPEN_ON_PLOTS = SELECT_OPEN + " and a.plot_id in (:plotIds) " + BY_DAY;

	private static final String SELECT_ALL_OPEN = SELECT_OPEN + BY_DAY;

	/** The open alerts of these crops, one for each crop and day (ATC-096). */
	private static final String COUNT_OPEN = """
			select count(*)
			from weather_alerts a
			    join weather_alert_rules r on r.id = a.rule_id
			where a.crop_cycle_id = any (cast(:cycleIds as bigint[]))
			  and a.forecast_date >= :today
			  and a.withdrawn_at is null
			  and a.dismissed_at is null
			  and r.is_active
			""";

	private static final String DISMISS = """
			update weather_alerts
			set dismissed_at = coalesce(dismissed_at, now()), updated_at = now()
			where id in (:ids) and plot_id in (:plotIds)
			""";

	private final JdbcClient jdbc;

	AlertQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The rules that are switched on. */
	public List<AlertRule> findActiveRules() {
		return this.jdbc.sql(SELECT_RULES)
			.query((row, number) -> new AlertRule(row.getInt("id"), row.getObject("crop_id", Integer.class),
					row.getString("crop_stage"), AlertCondition.valueOf(row.getString("condition")),
					row.getBigDecimal("threshold_value")))
			.list();
	}

	/** Saves everything one check found, or nothing of it. */
	@Transactional
	public void save(Instant fetchedAt, Findings findings) {
		for (Finding found : findings.raised()) {
			this.jdbc.sql(RAISE)
				.param("ruleId", found.ruleId())
				.param("date", found.date())
				.param("value", found.value())
				.param("fetchedAt", fetchedAt.atOffset(ZoneOffset.UTC))
				.param("plotIds", found.crops().stream().map(ActiveCrop::plotId).toArray(Long[]::new))
				.param("cycleIds", cycleIds(found.crops()))
				.update();
		}
		for (Finding over : findings.over()) {
			withdraw(WITHDRAW_DAY, over);
		}
		for (Finding unfit : findings.noLongerFits()) {
			withdraw(WITHDRAW_FROM, unfit);
		}
	}

	private void withdraw(String sql, Finding finding) {
		this.jdbc.sql(sql)
			.param("ruleId", finding.ruleId())
			.param("cycleIds", cycleIds(finding.crops()))
			.param("date", finding.date())
			.update();
	}

	/** The alerts on these plots from today on. */
	public List<AlertRow> findOpen(Collection<Long> plotIds, LocalDate today) {
		if (plotIds.isEmpty()) {
			return List.of();
		}
		return this.jdbc.sql(SELECT_OPEN_ON_PLOTS)
			.param("plotIds", plotIds)
			.param("today", today)
			.query(AlertQueries::row)
			.list();
	}

	/** The alerts of all farmers from today on, for background jobs only (ATC-038). */
	public List<AlertRow> findAllOpen(LocalDate today) {
		return this.jdbc.sql(SELECT_ALL_OPEN).param("today", today).query(AlertQueries::row).list();
	}

	/**
	 * How many alerts these crops have from today on (ATC-096).
	 * @param cycleIds the crops that grow now on plots in use
	 */
	public long countOpen(Collection<Long> cycleIds, LocalDate today) {
		if (cycleIds.isEmpty()) {
			return 0;
		}
		return this.jdbc.sql(COUNT_OPEN)
			.param("cycleIds", cycleIds.toArray(Long[]::new))
			.param("today", today)
			.query(Long.class)
			.single();
	}

	/**
	 * Hides these alerts for the farmer of these plots.
	 * @return how many of them are on these plots
	 */
	public int dismiss(Collection<Long> ids, Collection<Long> plotIds) {
		if (ids.isEmpty() || plotIds.isEmpty()) {
			return 0;
		}
		return this.jdbc.sql(DISMISS).param("ids", ids).param("plotIds", plotIds).update();
	}

	private static Long[] cycleIds(List<ActiveCrop> crops) {
		return crops.stream().map(ActiveCrop::cycleId).toArray(Long[]::new);
	}

	private static AlertRow row(ResultSet row, int number) throws SQLException {
		return new AlertRow(row.getLong("id"), row.getLong("plot_id"), row.getLong("crop_cycle_id"),
				row.getInt("rule_id"), AlertCondition.valueOf(row.getString("condition")), row.getString("message_en"),
				row.getString("message_si"), row.getString("message_ta"),
				row.getObject("forecast_date", LocalDate.class), row.getBigDecimal("forecast_value"),
				row.getObject("forecast_fetched_at", OffsetDateTime.class).toInstant());
	}

	/**
	 * What one check of a district found.
	 *
	 * @param raised the risks
	 * @param over days with a forecast that shows no risk: an older alert is withdrawn
	 * @param noLongerFits crops a rule is not for, for example after a stage change:
	 * their alerts are withdrawn from this day on
	 */
	public record Findings(List<Finding> raised, List<Finding> over, List<Finding> noLongerFits) {

	}

	/**
	 * One rule on one day, for the crops it is about.
	 *
	 * @param value the value in the forecast, or {@code null} when it does not matter
	 */
	public record Finding(int ruleId, LocalDate date, BigDecimal value, List<ActiveCrop> crops) {

	}

	/** One alert to show, with the text of its rule. */
	public record AlertRow(long id, long plotId, long cycleId, int ruleId, AlertCondition condition, String messageEn,
			String messageSi, String messageTa, LocalDate date, BigDecimal value, Instant fetchedAt) {

	}

}
