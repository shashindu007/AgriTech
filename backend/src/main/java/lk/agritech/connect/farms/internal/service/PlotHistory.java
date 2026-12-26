package lk.agritech.connect.farms.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.internal.domain.PlotChangeKind;
import lk.agritech.connect.farms.internal.domain.PlotConditions;
import lk.agritech.connect.farms.internal.domain.PlotField;
import lk.agritech.connect.farms.internal.repository.PlotChangeQueries;
import lk.agritech.connect.farms.internal.web.dto.PlotChangeResponse;
import lk.agritech.connect.farms.internal.web.dto.PlotResponse;

import org.springframework.stereotype.Component;

/**
 * The change history a farmer sees on a plot (ATC-015): when it was added, what changed
 * and when it was removed. It is written in the same transaction as the plot, so a save
 * that fails leaves no history behind. <strong>The place of a plot is private</strong>:
 * the history only says that it was saved, moved or removed.
 */
@Component
class PlotHistory {

	/**
	 * The most entries a farmer gets back; about a year of weekly changes to every field.
	 */
	static final int LIMIT = 200;

	static final String PLACE_SAVED = "SET";

	private final PlotChangeQueries changes;

	PlotHistory(PlotChangeQueries changes) {
		this.changes = changes;
	}

	void added(long plotId, long actorId) {
		this.changes.insert(plotId, actorId, PlotChangeKind.ADDED, null, null, null);
	}

	/** Does nothing when the plot was saved without a change. */
	void changed(PlotResponse before, PlotResponse after, long actorId) {
		for (Difference difference : differences(before, after)) {
			this.changes.insert(after.id(), actorId, PlotChangeKind.CHANGED, difference.field(), difference.before(),
					difference.after());
		}
	}

	void removed(long plotId, long actorId) {
		this.changes.insert(plotId, actorId, PlotChangeKind.REMOVED, null, null, null);
	}

	/**
	 * Newest first, at most {@link #LIMIT}. The caller checks that the plot is the
	 * farmer's.
	 */
	List<PlotChangeResponse> list(long plotId) {
		return this.changes.list(plotId, LIMIT)
			.stream()
			.map((row) -> new PlotChangeResponse(row.changedAt(), row.kind(), row.field(), row.oldValue(),
					row.newValue()))
			.toList();
	}

	/** The fields that differ, in the order a farmer reads the plot form. */
	static List<Difference> differences(PlotResponse before, PlotResponse after) {
		List<Difference> found = new ArrayList<>();
		add(found, PlotField.NAME, before.name(), after.name());
		add(found, PlotField.AREA, area(before), area(after));
		add(found, PlotField.AREA_METHOD, code(before.areaMethod()), code(after.areaMethod()));
		if (!Objects.equals(before.location(), after.location())) {
			// Recorded even when both are SET: the pin was moved
			found.add(new Difference(PlotField.LOCATION, place(before.location()), place(after.location())));
		}
		PlotConditions was = conditions(before);
		PlotConditions now = conditions(after);
		add(found, PlotField.SOIL_TYPE, code(was.soilType()), code(now.soilType()));
		add(found, PlotField.IRRIGATION, code(was.irrigation()), code(now.irrigation()));
		add(found, PlotField.WATER_SOURCE, code(was.waterSource()), code(now.waterSource()));
		return found;
	}

	private static void add(List<Difference> found, PlotField field, String before, String after) {
		if (!Objects.equals(before, after)) {
			found.add(new Difference(field, before, after));
		}
	}

	/** For example {@code 2.5 ACRE}: the number without trailing zeros, then the unit. */
	private static String area(PlotResponse plot) {
		BigDecimal value = plot.areaValue();
		return (value != null) ? value.stripTrailingZeros().toPlainString() + " " + plot.areaUnitCode() : null;
	}

	private static String place(PlotLocation location) {
		return (location != null) ? PLACE_SAVED : null;
	}

	private static PlotConditions conditions(PlotResponse plot) {
		return (plot.conditions() != null) ? plot.conditions() : PlotConditions.UNKNOWN;
	}

	private static String code(Enum<?> value) {
		return (value != null) ? value.name() : null;
	}

	/** One field that changed, with the values as the history saves them. */
	record Difference(PlotField field, String before, String after) {

	}

}
