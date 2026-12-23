package lk.agritech.connect.weather.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.weather.internal.domain.WarningContent;
import lk.agritech.connect.weather.internal.domain.WarningSeverity;
import lk.agritech.connect.weather.internal.repository.WarningRow;

/**
 * An active official warning, as farmers see it (ATC-035).
 */
@Schema(description = "An official severe-weather warning. Always show its source and issue time.")
public record WeatherWarningResponse(long id,
		@Schema(description = "Who issued it.", example = "DEPT_OF_METEOROLOGY") String source,
		WarningSeverity severity, String titleEn, String titleSi, String messageEn, String messageSi,
		@Schema(nullable = true, description = "The official page of this warning.") String sourceUrl,
		@Schema(description = "When the source issued it.") Instant issuedAt,
		@Schema(description = "It is no longer shown from this moment.") Instant validUntil) {

	public static WeatherWarningResponse of(WarningRow row) {
		WarningContent content = row.content();
		return new WeatherWarningResponse(row.id(), row.source(), content.severity(), content.titleEn(),
				content.titleSi(), content.messageEn(), content.messageSi(), content.sourceUrl(), content.issuedAt(),
				content.validUntil());
	}

}
