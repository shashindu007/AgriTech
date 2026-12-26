package lk.agritech.connect.guidance.internal.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.guidance.internal.domain.AnnouncementState;
import lk.agritech.connect.guidance.internal.domain.AudienceRole;
import lk.agritech.connect.guidance.internal.repository.AnnouncementRow;

/** An announcement as administrators see it (ATC-095), also when it is over. */
public record AdminAnnouncementResponse(long id, String titleEn, String titleSi, String textEn, String textSi,
		@Schema(nullable = true, description = "Empty: every role.") AudienceRole role,
		@Schema(description = "Empty: every district.") List<Integer> districtIds, LocalDate startsOn, LocalDate endsOn,
		@Schema(description = "One that is OVER can no longer be changed.") AnnouncementState state,
		@Schema(nullable = true, description = "When it was ended early.") Instant endedAt,
		@Schema(description = "Send it back with a correction. An older version is refused (409).") int version,
		Instant createdAt, Instant updatedAt) {

	public static AdminAnnouncementResponse of(AnnouncementRow row, LocalDate today) {
		AnnouncementContent content = row.content();
		return new AdminAnnouncementResponse(row.id(), content.titleEn(), content.titleSi(), content.textEn(),
				content.textSi(), content.role(), content.districtIds(), content.startsOn(), content.endsOn(),
				row.state(today), row.endedAt(), row.version(), row.createdAt(), row.updatedAt());
	}

}
