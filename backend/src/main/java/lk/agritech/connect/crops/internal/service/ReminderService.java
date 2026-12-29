package lk.agritech.connect.crops.internal.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.domain.ReminderNotice;
import lk.agritech.connect.crops.internal.domain.ReminderRules;
import lk.agritech.connect.crops.internal.domain.ReminderStatus;
import lk.agritech.connect.crops.internal.domain.RepeatRule;
import lk.agritech.connect.crops.internal.repository.ReminderQueries;
import lk.agritech.connect.crops.internal.repository.ReminderQueries.Reminder;
import lk.agritech.connect.crops.internal.repository.ReminderQueries.ReminderRow;
import lk.agritech.connect.crops.internal.web.dto.CropCycleResponse;
import lk.agritech.connect.crops.internal.web.dto.FinishedReminderResponse;
import lk.agritech.connect.crops.internal.web.dto.ReminderNoticeResponse;
import lk.agritech.connect.crops.internal.web.dto.ReminderResponse;
import lk.agritech.connect.crops.internal.web.dto.SaveReminderRequest;
import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.NotificationsApi;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's task reminders (ATC-036). A repeating reminder has one open row, the next
 * one; finishing or skipping it adds the row after it. {@link DueReminderService} tells
 * the farmer when the work is due (ATC-085).
 */
@Service
public class ReminderService {

	/** Enough to look back; the full history is in the farm records. */
	private static final int DONE_SHOWN = 50;

	private static final String CLOSED = "This reminder is already done or removed.";

	private final ReminderQueries reminders;

	private final CropCycleService cycles;

	private final FarmsApi farms;

	private final NotificationsApi notifications;

	ReminderService(ReminderQueries reminders, CropCycleService cycles, FarmsApi farms,
			NotificationsApi notifications) {
		this.reminders = reminders;
		this.cycles = cycles;
		this.farms = farms;
		this.notifications = notifications;
	}

	/**
	 * My open reminders, the earliest first, or the last ones I finished.
	 * @throws InvalidInputException for removed reminders, which are not shown (400)
	 */
	@Transactional(readOnly = true)
	public List<ReminderResponse> list(long farmerId, ReminderStatus status) {
		List<ReminderRow> rows = switch (status) {
			case OPEN -> this.reminders.listOpen(farmerId);
			case DONE -> this.reminders.listDone(farmerId, DONE_SHOWN);
			case DISMISSED ->
				throw new InvalidInputException(List.of(new InvalidField("status", "Choose OPEN or DONE.")));
		};
		Map<Long, PlotSummary> plots = plotsInUse(farmerId);
		boolean wanted = remindersWanted(farmerId);
		Instant now = Instant.now();
		return rows.stream().map((row) -> toResponse(row, plots, noticeOf(row, wanted, now))).toList();
	}

	/**
	 * @throws InvalidInputException when a field does not fit (400)
	 * @throws NotFoundException when the crop or plot is not this farmer's (404)
	 * @throws ConflictException when the crop is finished (409)
	 */
	@Transactional
	public ReminderResponse create(long farmerId, SaveReminderRequest request) {
		long reminderId = this.reminders.insert(farmerId, checked(request, null, farmerId));
		return get(reminderId, farmerId);
	}

	/**
	 * Changes an open reminder. When it repeats, the later ones follow the new time.
	 * @throws InvalidInputException when a field does not fit (400)
	 * @throws NotFoundException when the reminder, crop or plot is not this farmer's
	 * (404)
	 * @throws ConflictException when the reminder is not open or the new crop is finished
	 * (409)
	 */
	@Transactional
	public ReminderResponse update(long reminderId, long farmerId, SaveReminderRequest request) {
		ReminderRow now = findForChange(reminderId, farmerId);
		checkOpen(now);
		this.reminders.update(reminderId, checked(request, now.reminder(), farmerId));
		return get(reminderId, farmerId);
	}

	/**
	 * Marks a reminder as done, and adds the next one when it repeats. A second call
	 * changes nothing.
	 * @throws NotFoundException when the reminder is not this farmer's (404)
	 * @throws ConflictException when the reminder was removed (409)
	 */
	@Transactional
	public FinishedReminderResponse finish(long reminderId, long farmerId) {
		ReminderRow now = findForChange(reminderId, farmerId);
		if (now.status() == ReminderStatus.DONE) {
			return new FinishedReminderResponse(get(reminderId, farmerId), null);
		}
		checkOpen(now);
		return close(now, farmerId, ReminderStatus.DONE);
	}

	/**
	 * Leaves out this time of a repeating reminder and adds the next one, for example
	 * when rain did the watering.
	 * @throws NotFoundException when the reminder is not this farmer's (404)
	 * @throws ConflictException when it is not open or does not repeat (409)
	 */
	@Transactional
	public FinishedReminderResponse skip(long reminderId, long farmerId) {
		ReminderRow now = findForChange(reminderId, farmerId);
		checkOpen(now);
		if (now.reminder().repeat() == null) {
			throw new ConflictException("Only a repeating reminder can be skipped. Change its time or remove it.");
		}
		return close(now, farmerId, ReminderStatus.DISMISSED);
	}

	/**
	 * Opens a reminder again that was marked as done by mistake.
	 * @throws NotFoundException when the reminder is not this farmer's (404)
	 * @throws ConflictException when it was removed or repeats, because then the next one
	 * is already there (409)
	 */
	@Transactional
	public ReminderResponse reopen(long reminderId, long farmerId) {
		ReminderRow now = findForChange(reminderId, farmerId);
		if (now.status() == ReminderStatus.DISMISSED) {
			throw new ConflictException(CLOSED);
		}
		if (now.reminder().repeat() != null) {
			throw new ConflictException("This reminder repeats. Change the time of the next one.");
		}
		this.reminders.setStatus(reminderId, ReminderStatus.OPEN);
		return get(reminderId, farmerId);
	}

	/**
	 * Removes an open reminder and all its repeats. A second call changes nothing.
	 * @throws NotFoundException when the reminder is not this farmer's (404)
	 * @throws ConflictException when the reminder is done (409)
	 */
	@Transactional
	public void remove(long reminderId, long farmerId) {
		ReminderRow now = findForChange(reminderId, farmerId);
		if (now.status() == ReminderStatus.DISMISSED) {
			return;
		}
		checkOpen(now);
		this.reminders.setStatus(reminderId, ReminderStatus.DISMISSED);
	}

	private FinishedReminderResponse close(ReminderRow now, long farmerId, ReminderStatus status) {
		this.reminders.setStatus(now.id(), status);
		Reminder reminder = now.reminder();
		// No more repeats for a finished crop or a plot that is not used any more
		boolean goesOn = reminder.repeat() != null && isInUse(now, plotsInUse(farmerId));
		Optional<Instant> next = goesOn ? reminder.repeat().nextAfter(reminder.dueAt(), Instant.now())
				: Optional.empty();
		return new FinishedReminderResponse(get(now.id(), farmerId),
				next.map((time) -> get(this.reminders.insert(farmerId, reminder.at(time)), farmerId)).orElse(null));
	}

	/**
	 * Checks the fields first and reports every problem at once, then the crop or plot.
	 * @param saved the reminder before the change, or null for a new one
	 */
	private Reminder checked(SaveReminderRequest request, Reminder saved, long farmerId) {
		// The form has no seconds
		Instant dueAt = request.dueAt().truncatedTo(ChronoUnit.MINUTES);
		List<InvalidField> errors = new ArrayList<>(ReminderRules.checkTask(request.reminderType(), request.title(),
				request.cropCycleId(), request.plotId()));
		errors.addAll(ReminderRules.checkTimes(dueAt, (saved != null) ? saved.dueAt() : null, request.repeatEveryDays(),
				request.repeatUntil(), Instant.now()));
		if (!errors.isEmpty()) {
			throw new InvalidInputException(errors);
		}
		RepeatRule repeat = (request.repeatEveryDays() != null)
				? new RepeatRule(request.repeatEveryDays(), request.repeatUntil()) : null;
		return new Reminder(request.reminderType(), request.title(), request.cropCycleId(),
				plotFor(request, saved, farmerId), dueAt, repeat);
	}

	/**
	 * The chosen plot, or the plot of the chosen crop. A saved reminder may keep a crop
	 * that was finished or a plot that was archived later.
	 */
	private Long plotFor(SaveReminderRequest request, Reminder saved, long farmerId) {
		Long cycleId = request.cropCycleId();
		if (cycleId != null) {
			if (saved != null && cycleId.equals(saved.cropCycleId())) {
				return saved.plotId();
			}
			CropCycleResponse cycle = this.cycles.get(cycleId, farmerId);
			if (cycle.status() != CycleStatus.ACTIVE) {
				throw new ConflictException("This crop is finished. Choose a crop that is still growing.");
			}
			return cycle.plotId();
		}
		Long plotId = request.plotId();
		boolean keepsPlot = saved != null && saved.cropCycleId() == null && plotId != null
				&& plotId.equals(saved.plotId());
		if (plotId != null && !keepsPlot && this.farms.findOwnedPlot(plotId, farmerId).isEmpty()) {
			throw new NotFoundException("Plot");
		}
		return plotId;
	}

	private ReminderRow findForChange(long reminderId, long farmerId) {
		return this.reminders.findForChange(reminderId, farmerId).orElseThrow(ReminderService::notFound);
	}

	private static void checkOpen(ReminderRow reminder) {
		if (reminder.status() != ReminderStatus.OPEN) {
			throw new ConflictException(CLOSED);
		}
	}

	private ReminderResponse get(long reminderId, long farmerId) {
		ReminderRow row = this.reminders.find(reminderId, farmerId).orElseThrow(ReminderService::notFound);
		return toResponse(row, plotsInUse(farmerId), noticeOf(row, remindersWanted(farmerId), Instant.now()));
	}

	private boolean remindersWanted(long farmerId) {
		return this.notifications.isWanted(farmerId, NotificationType.CROP_REMINDER);
	}

	private static ReminderNoticeResponse noticeOf(ReminderRow row, boolean wanted, Instant now) {
		return ReminderNotice
			.of(row.reminder().dueAt(), row.status() == ReminderStatus.OPEN, row.delivery(), wanted, now)
			.map((notice) -> new ReminderNoticeResponse(notice,
					(notice == ReminderNotice.SENT) ? row.delivery().at() : null))
			.orElse(null);
	}

	/** The farmer's plots in use, by ID. An archived plot is not in it. */
	private Map<Long, PlotSummary> plotsInUse(long farmerId) {
		return this.farms.findOwnedPlots(farmerId)
			.stream()
			.collect(Collectors.toMap(PlotSummary::id, Function.identity()));
	}

	private static boolean isInUse(ReminderRow row, Map<Long, PlotSummary> plots) {
		Long plotId = row.reminder().plotId();
		boolean plotInUse = plotId == null || plots.containsKey(plotId);
		return plotInUse && (row.cycleStatus() == null || row.cycleStatus() == CycleStatus.ACTIVE);
	}

	/**
	 * @param notice what to say about its notification, or null to say nothing
	 */
	static ReminderResponse toResponse(ReminderRow row, Map<Long, PlotSummary> plots, ReminderNoticeResponse notice) {
		Reminder reminder = row.reminder();
		RepeatRule repeat = reminder.repeat();
		PlotSummary plot = (reminder.plotId() != null) ? plots.get(reminder.plotId()) : null;
		return new ReminderResponse(row.id(), reminder.type(), reminder.title(), reminder.cropCycleId(), row.crop(),
				reminder.plotId(), (plot != null) ? plot.name() : null,
				(plot != null) ? Integer.valueOf(plot.districtId()) : null, isInUse(row, plots), reminder.dueAt(),
				(repeat != null) ? repeat.everyDays() : null, (repeat != null) ? repeat.until() : null, row.status(),
				notice);
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Reminder");
	}

}
