package lk.agritech.connect.crops.internal.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.domain.ReminderDelivery;
import lk.agritech.connect.crops.internal.domain.ReminderStatus;
import lk.agritech.connect.crops.internal.domain.ReminderType;
import lk.agritech.connect.crops.internal.domain.RepeatRule;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Database work for task reminders (ATC-036), with plain SQL. Every query for a request
 * is limited to one farmer, so a reminder of someone else is simply not found.
 */
@Repository
public class ReminderQueries {

	private static final String SELECT_REMINDERS = """
			select r.id, r.reminder_type, r.title, r.crop_cycle_id, r.plot_id, r.due_at, r.repeat_rule, r.status,
			       r.notified_due_at, r.notified_at, r.notify_result,
			       c.status as cycle_status, crop.name_en, crop.name_si, crop.name_ta
			from farm_reminders r
			    left join crop_cycles c on c.id = r.crop_cycle_id
			    left join crops crop on crop.id = c.crop_id
			where r.farmer_id = :farmerId
			""";

	private static final String LIST_OPEN = SELECT_REMINDERS + "and r.status = 'OPEN' order by r.due_at, r.id";

	private static final String LIST_DONE = SELECT_REMINDERS
			+ "and r.status = 'DONE' order by r.updated_at desc, r.id desc limit :limit";

	/** Open or done in this time, and all open ones that are late now. */
	private static final String LIST_FOR_TIMELINE = SELECT_REMINDERS + """
			and ((r.status in ('OPEN', 'DONE') and r.due_at >= :from and r.due_at < :until)
			     or (r.status = 'OPEN' and r.due_at < :now))
			order by r.due_at, r.id
			""";

	private static final String FIND = SELECT_REMINDERS + "and r.id = :id";

	/**
	 * A second tap waits here until the first one is saved, so it sees the new status.
	 */
	private static final String LOCK = "select id from farm_reminders where id = :id and farmer_id = :farmerId for update";

	private static final String INSERT = """
			insert into farm_reminders (farmer_id, crop_cycle_id, plot_id, reminder_type, title, due_at, repeat_rule)
			values (:farmerId, :cycleId, :plotId, :type, :title, :dueAt, :repeatRule)
			returning id
			""";

	private static final String UPDATE = """
			update farm_reminders
			set crop_cycle_id = :cycleId, plot_id = :plotId, reminder_type = :type, title = :title, due_at = :dueAt,
			    repeat_rule = :repeatRule, updated_at = now()
			where id = :id
			""";

	private static final String SET_STATUS = """
			update farm_reminders set status = :status, updated_at = now() where id = :id
			""";

	/** Open, due in this time, and not announced for this due time yet. */
	private static final String IS_DUE = """
			r.status = 'OPEN' and r.due_at > :after and r.due_at <= :until
			and r.notified_due_at is distinct from r.due_at
			""";

	/** Of all farmers; only the job may use it. */
	private static final String LIST_DUE = "select r.id from farm_reminders r where " + IS_DUE
			+ " and r.id > :afterId order by r.id limit :limit";

	/**
	 * Waits for a change that the farmer is saving, and then looks again if the work is
	 * still due.
	 */
	private static final String LOCK_DUE = """
			select r.id, r.farmer_id, r.reminder_type, r.title, r.due_at, crop.name_en, crop.name_si, crop.name_ta
			from farm_reminders r
			    left join crop_cycles c on c.id = r.crop_cycle_id
			    left join crops crop on crop.id = c.crop_id
			where r.id = :id and
			""" + IS_DUE + " for update of r";

	/** Not a change of the farmer, so updated_at stays. */
	private static final String SAVE_DELIVERY = """
			update farm_reminders set notified_due_at = :dueAt, notified_at = :at, notify_result = :result where id = :id
			""";

	private static final String SENT = "SENT";

	private static final String SWITCHED_OFF = "SWITCHED_OFF";

	private final JdbcClient jdbc;

	ReminderQueries(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	/** The open reminders, the earliest first. */
	public List<ReminderRow> listOpen(long farmerId) {
		return this.jdbc.sql(LIST_OPEN).param("farmerId", farmerId).query(ReminderQueries::row).list();
	}

	/** The reminders marked as done, the last one first. */
	public List<ReminderRow> listDone(long farmerId, int limit) {
		return this.jdbc.sql(LIST_DONE)
			.param("farmerId", farmerId)
			.param("limit", limit)
			.query(ReminderQueries::row)
			.list();
	}

	/**
	 * The open and done reminders of this time and all late ones, the earliest first
	 * (ATC-024).
	 * @param until this moment itself is not included
	 */
	public List<ReminderRow> listForTimeline(long farmerId, Instant from, Instant until, Instant now) {
		return this.jdbc.sql(LIST_FOR_TIMELINE)
			.param("farmerId", farmerId)
			.param("from", from.atOffset(ZoneOffset.UTC))
			.param("until", until.atOffset(ZoneOffset.UTC))
			.param("now", now.atOffset(ZoneOffset.UTC))
			.query(ReminderQueries::row)
			.list();
	}

	public Optional<ReminderRow> find(long reminderId, long farmerId) {
		return this.jdbc.sql(FIND)
			.param("id", reminderId)
			.param("farmerId", farmerId)
			.query(ReminderQueries::row)
			.optional();
	}

	/**
	 * Reads the reminder and keeps others from changing it until the transaction ends.
	 */
	public Optional<ReminderRow> findForChange(long reminderId, long farmerId) {
		boolean locked = this.jdbc.sql(LOCK)
			.param("id", reminderId)
			.param("farmerId", farmerId)
			.query(Long.class)
			.optional()
			.isPresent();
		return locked ? find(reminderId, farmerId) : Optional.empty();
	}

	/**
	 * @return the ID of the new open reminder
	 */
	public long insert(long farmerId, Reminder reminder) {
		return withReminder(this.jdbc.sql(INSERT), reminder).param("farmerId", farmerId).query(Long.class).single();
	}

	public void update(long reminderId, Reminder reminder) {
		withReminder(this.jdbc.sql(UPDATE), reminder).param("id", reminderId).update();
	}

	public void setStatus(long reminderId, ReminderStatus status) {
		this.jdbc.sql(SET_STATUS).param("id", reminderId).param("status", status.name()).update();
	}

	/**
	 * The IDs of the open reminders of all farmers that became due in this time and were
	 * not announced yet, in order. For the job that tells the farmers (ATC-085).
	 * @param afterId the last ID of the batch before, or 0
	 */
	public List<Long> listDue(Instant after, Instant until, long afterId, int limit) {
		return this.jdbc.sql(LIST_DUE)
			.param("after", after.atOffset(ZoneOffset.UTC))
			.param("until", until.atOffset(ZoneOffset.UTC))
			.param("afterId", afterId)
			.param("limit", limit)
			.query(Long.class)
			.list();
	}

	/**
	 * One of {@link #listDue}, when it is still due and not announced. It cannot change
	 * until the transaction ends, so two runs at the same time never both send it.
	 */
	public Optional<DueReminder> lockDue(long reminderId, Instant after, Instant until) {
		return this.jdbc.sql(LOCK_DUE)
			.param("id", reminderId)
			.param("after", after.atOffset(ZoneOffset.UTC))
			.param("until", until.atOffset(ZoneOffset.UTC))
			.query((row, number) -> new DueReminder(row.getLong("id"), row.getLong("farmer_id"),
					ReminderType.valueOf(row.getString("reminder_type")), row.getString("title"),
					row.getObject("due_at", OffsetDateTime.class).toInstant(),
					(row.getString("name_en") != null) ? new TranslatedNames(row.getString("name_en"),
							row.getString("name_si"), row.getString("name_ta")) : null))
			.optional();
	}

	/** Keeps what the job did. Call {@link #lockDue} first. */
	public void saveDelivery(long reminderId, ReminderDelivery delivery) {
		this.jdbc.sql(SAVE_DELIVERY)
			.param("id", reminderId)
			.param("dueAt", delivery.dueAt().atOffset(ZoneOffset.UTC))
			.param("at", delivery.at().atOffset(ZoneOffset.UTC))
			.param("result", delivery.sent() ? SENT : SWITCHED_OFF)
			.update();
	}

	private static JdbcClient.StatementSpec withReminder(JdbcClient.StatementSpec statement, Reminder reminder) {
		return statement.param("cycleId", reminder.cropCycleId(), Types.BIGINT)
			.param("plotId", reminder.plotId(), Types.BIGINT)
			.param("type", reminder.type().name())
			.param("title", reminder.title(), Types.VARCHAR)
			.param("dueAt", reminder.dueAt().atOffset(ZoneOffset.UTC))
			.param("repeatRule", (reminder.repeat() != null) ? reminder.repeat().toText() : null, Types.VARCHAR);
	}

	private static ReminderRow row(ResultSet row, int number) throws SQLException {
		String repeat = row.getString("repeat_rule");
		// getObject keeps an empty ID as null (getLong would turn it into 0)
		Reminder reminder = new Reminder(ReminderType.valueOf(row.getString("reminder_type")), row.getString("title"),
				row.getObject("crop_cycle_id", Long.class), row.getObject("plot_id", Long.class),
				row.getObject("due_at", OffsetDateTime.class).toInstant(),
				(repeat != null) ? RepeatRule.parse(repeat) : null);
		String cycleStatus = row.getString("cycle_status");
		boolean hasCrop = cycleStatus != null;
		return new ReminderRow(row.getLong("id"), reminder, ReminderStatus.valueOf(row.getString("status")),
				hasCrop ? CycleStatus.valueOf(cycleStatus) : null,
				hasCrop ? new TranslatedNames(row.getString("name_en"), row.getString("name_si"),
						row.getString("name_ta")) : null,
				delivery(row));
	}

	private static ReminderDelivery delivery(ResultSet row) throws SQLException {
		OffsetDateTime dueAt = row.getObject("notified_due_at", OffsetDateTime.class);
		return (dueAt != null) ? new ReminderDelivery(dueAt.toInstant(),
				row.getObject("notified_at", OffsetDateTime.class).toInstant(),
				SENT.equals(row.getString("notify_result"))) : null;
	}

	/**
	 * What the farmer wants to be reminded of. With a crop, the plot is the one of that
	 * crop. The title, crop, plot and repeat may be null.
	 */
	public record Reminder(ReminderType type, String title, Long cropCycleId, Long plotId, Instant dueAt,
			RepeatRule repeat) {

		/** The same work at another time. */
		public Reminder at(Instant time) {
			return new Reminder(this.type, this.title, this.cropCycleId, this.plotId, time, this.repeat);
		}

	}

	/** A reminder whose time has come; the title and crop may be null. */
	public record DueReminder(long id, long farmerId, ReminderType type, String title, Instant dueAt,
			TranslatedNames crop) {

	}

	/**
	 * A saved reminder, with the status and names of its crop (null without one).
	 *
	 * @param delivery what the job did, or null when it did nothing yet
	 */
	public record ReminderRow(long id, Reminder reminder, ReminderStatus status, CycleStatus cycleStatus,
			TranslatedNames crop, ReminderDelivery delivery) {

	}

}
