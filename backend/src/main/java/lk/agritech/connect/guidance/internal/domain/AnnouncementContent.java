package lk.agritech.connect.guidance.internal.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * What an administrator enters for one announcement (ATC-095). Text is trimmed and
 * districts are sorted without doubles, so two equal announcements compare as equal.
 *
 * @param role who it is for, or null for every role
 * @param districtIds where it is for; empty for every district. With a role, both must
 * match
 * @param startsOn the first day, in Sri Lanka
 * @param endsOn the last day; it is shown until the end of that day
 */
public record AnnouncementContent(String titleEn, String titleSi, String textEn, String textSi, AudienceRole role,
		List<Integer> districtIds, LocalDate startsOn, LocalDate endsOn) {

	public AnnouncementContent {
		titleEn = titleEn.strip();
		titleSi = titleSi.strip();
		textEn = textEn.strip();
		textSi = textSi.strip();
		districtIds = districtIds.stream().distinct().sorted().toList();
	}

}
