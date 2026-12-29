package lk.agritech.connect.crops.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.ReminderNotice;

/**
 * The notification of a reminder (ATC-089).
 *
 * @param sentAt when the farmer was told; only with {@code SENT}
 */
public record ReminderNoticeResponse(ReminderNotice state, @Schema(nullable = true) Instant sentAt) {

}
