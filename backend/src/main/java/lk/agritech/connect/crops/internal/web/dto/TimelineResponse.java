package lk.agritech.connect.crops.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** The farm calendar of one farmer for some days (ATC-024). */
@Schema(description = "My farm calendar for the days I asked for.")
public record TimelineResponse(@Schema(
		description = "Open reminders whose time is over, from any day, the oldest first.") List<TimelineItemResponse> late,
		@Schema(description = "Everything on the days I asked for, in date order. Late reminders of these days are "
				+ "here too.") List<TimelineItemResponse> items) {

}
