package lk.agritech.connect.guidance.internal.repository;

import java.time.Instant;
import java.time.LocalDate;

import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.guidance.internal.domain.AnnouncementRules;
import lk.agritech.connect.guidance.internal.domain.AnnouncementState;

/**
 * One saved announcement (ATC-095).
 *
 * @param endedAt when an administrator ended it early, or null
 */
public record AnnouncementRow(long id, AnnouncementContent content, Instant endedAt, int version, Instant createdAt,
		Instant updatedAt) {

	public AnnouncementState state(LocalDate today) {
		return AnnouncementRules.state(this.content.startsOn(), this.content.endsOn(), this.endedAt != null, today);
	}

}
