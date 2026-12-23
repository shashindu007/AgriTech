package lk.agritech.connect.weather.internal.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * What an administrator enters for one official warning (ATC-035). Text is trimmed, an
 * empty link is null, times are whole seconds and districts are sorted without doubles,
 * so two equal warnings compare as equal.
 */
public record WarningContent(WarningSeverity severity, String titleEn, String titleSi, String messageEn,
		String messageSi, String sourceUrl, Instant issuedAt, Instant validUntil, List<Integer> districtIds) {

	public WarningContent {
		titleEn = clean(titleEn);
		titleSi = clean(titleSi);
		messageEn = clean(messageEn);
		messageSi = clean(messageSi);
		sourceUrl = clean(sourceUrl);
		issuedAt = issuedAt.truncatedTo(ChronoUnit.SECONDS);
		validUntil = validUntil.truncatedTo(ChronoUnit.SECONDS);
		districtIds = districtIds.stream().distinct().sorted().toList();
	}

	/** The text without spaces around it, or null when nothing is left. */
	public static String clean(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.strip();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
