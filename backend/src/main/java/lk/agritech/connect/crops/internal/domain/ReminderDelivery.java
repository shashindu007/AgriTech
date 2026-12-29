package lk.agritech.connect.crops.internal.domain;

import java.time.Instant;

/**
 * What the job did when a reminder was due (ATC-089).
 *
 * @param dueAt the time that was announced; the farmer may have moved the work since
 * @param at when the job did it
 * @param sent false when the farmer had switched reminders off
 */
public record ReminderDelivery(Instant dueAt, Instant at, boolean sent) {

}
