package lk.agritech.connect.weather.internal.web.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.weather.internal.domain.WarningContent;
import lk.agritech.connect.weather.internal.domain.WarningRules;
import lk.agritech.connect.weather.internal.domain.WarningSeverity;
import lk.agritech.connect.weather.internal.repository.WarningRow;

/**
 * An official warning as administrators see it (ATC-035), also when it is over.
 */
@Schema(description = "An official severe-weather warning with its districts, for administrators.")
public record AdminWeatherWarningResponse(long id, String source, WarningSeverity severity, String titleEn,
		String titleSi, String messageEn, String messageSi, @Schema(nullable = true) String sourceUrl, Instant issuedAt,
		Instant validUntil, List<Integer> districtIds,
		@Schema(description = "True while farmers see it. Only then can it be corrected or ended.") boolean active,
		@Schema(description = "Send it back with a correction. An older version is refused (409).") int version,
		@Schema(description = "When it was typed in.") Instant createdAt, Instant updatedAt) {

	public static AdminWeatherWarningResponse of(WarningRow row, Instant now) {
		WarningContent content = row.content();
		return new AdminWeatherWarningResponse(row.id(), row.source(), content.severity(), content.titleEn(),
				content.titleSi(), content.messageEn(), content.messageSi(), content.sourceUrl(), content.issuedAt(),
				content.validUntil(), content.districtIds(),
				WarningRules.isActive(content.issuedAt(), content.validUntil(), now), row.version(), row.createdAt(),
				row.updatedAt());
	}

}
