package lk.agritech.connect.farms.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.farms.internal.domain.PlotChangeKind;
import lk.agritech.connect.farms.internal.domain.PlotField;

/**
 * One entry in the history of a plot (ATC-015). The changes of one save have the same
 * time.
 */
@Schema(description = "One entry in the history of a plot. The changes of one save have the same time.")
public record PlotChangeResponse(Instant changedAt, PlotChangeKind kind,
		@Schema(nullable = true, description = "Which part changed; only for CHANGED") PlotField field,
		@Schema(nullable = true,
				description = "The value before. AREA: the number and the unit code, for example '2.5 ACRE'. "
						+ "LOCATION: 'SET' or null, never the coordinates. Codes for the other lists.") String oldValue,
		@Schema(nullable = true, description = "The value after, in the same form as oldValue.") String newValue) {

}
