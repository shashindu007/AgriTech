package lk.agritech.connect.farms.internal.service;

import java.math.BigDecimal;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lk.agritech.connect.farms.internal.web.dto.Measurements;
import lk.agritech.connect.farms.internal.web.dto.PlotResponse;
import lk.agritech.connect.shared.audit.AuditEntry;
import lk.agritech.connect.shared.audit.AuditLog;

import org.springframework.stereotype.Component;

/**
 * The one place where the farms module records changes for the audit history (ATC-097): a
 * plot's name, area, unit, soil and water (ATC-014), and that it was removed. <strong>The
 * place of a plot is private</strong>, so only the fact that it changed is recorded,
 * never the coordinates.
 */
@Component
class PlotAuditTrail {

	/** Audit action names. Never rename them: old rows keep the old name. */
	static final String CHANGED = "PLOT_CHANGED";

	static final String ARCHIVED = "PLOT_ARCHIVED";

	private static final String ENTITY = "plots";

	private final AuditLog audit;

	PlotAuditTrail(AuditLog audit) {
		this.audit = audit;
	}

	/** Does nothing when the plot was saved without a change. */
	void changed(PlotResponse before, PlotResponse after, long actorId) {
		boolean locationChanged = !Objects.equals(before.location(), after.location());
		PlotValues oldValues = PlotValues.of(before);
		PlotValues newValues = PlotValues.of(after);
		if (locationChanged || !oldValues.equals(newValues)) {
			this.audit.record(new AuditEntry(actorId, CHANGED, ENTITY, after.id(), null, oldValues,
					new NewValues(newValues, locationChanged)));
		}
	}

	void archived(PlotResponse plot, long actorId) {
		this.audit.record(new AuditEntry(actorId, ARCHIVED, ENTITY, plot.id(), null, PlotValues.of(plot), null));
	}

	/**
	 * The length and width are null for an area that the farmer entered; the soil and
	 * water are null when not known.
	 */
	record PlotValues(String name, BigDecimal areaValue, String areaUnitCode, BigDecimal areaSqM, BigDecimal length,
			BigDecimal width, String lengthUnit, String soilType, String irrigation, String waterSource) {

		static PlotValues of(PlotResponse plot) {
			Measurements measured = plot.measurements();
			return new PlotValues(plot.name(), plot.areaValue(), plot.areaUnitCode(), plot.areaSqM(),
					(measured != null) ? measured.length() : null, (measured != null) ? measured.width() : null,
					(measured != null) ? measured.unit().name() : null, name(plot.conditions().soilType()),
					name(plot.conditions().irrigation()), name(plot.conditions().waterSource()));
		}

		private static String name(Enum<?> code) {
			return (code != null) ? code.name() : null;
		}

	}

	/** The same fields as before, side by side with the note about the place. */
	record NewValues(@JsonUnwrapped PlotValues plot, boolean locationChanged) {

	}

}
