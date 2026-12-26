package lk.agritech.connect.guidance.internal.web.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.AnnouncementContent;
import lk.agritech.connect.guidance.internal.domain.AudienceRole;
import lk.agritech.connect.guidance.internal.repository.AnnouncementRow;

/** An announcement as users see it (ATC-095). */
@Schema(description = "An official announcement for this user. Plain text, never HTML.")
public record AnnouncementResponse(long id, String titleEn, String titleSi, String textEn, String textSi,
		@Schema(nullable = true, description = "Empty: every role.") AudienceRole role,
		@Schema(description = "Empty: every district.") List<Integer> districtIds, LocalDate startsOn,
		@Schema(description = "Shown until the end of this day.") LocalDate endsOn) {

	public static AnnouncementResponse of(AnnouncementRow row) {
		AnnouncementContent content = row.content();
		return new AnnouncementResponse(row.id(), content.titleEn(), content.titleSi(), content.textEn(),
				content.textSi(), content.role(), content.districtIds(), content.startsOn(), content.endsOn());
	}

}
