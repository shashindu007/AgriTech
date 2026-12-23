package lk.agritech.connect.weather.internal.repository;

import java.time.Instant;

import lk.agritech.connect.weather.internal.domain.WarningContent;

/** One saved official warning with its districts (ATC-035). */
public record WarningRow(long id, String source, WarningContent content, int version, Instant createdAt,
		Instant updatedAt) {

}
