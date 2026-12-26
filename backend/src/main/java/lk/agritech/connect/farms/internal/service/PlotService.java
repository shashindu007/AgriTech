package lk.agritech.connect.farms.internal.service;

import java.math.BigDecimal;
import java.util.List;

import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.internal.domain.AreaMethod;
import lk.agritech.connect.farms.internal.domain.AreaRules;
import lk.agritech.connect.farms.internal.domain.PlotConditions;
import lk.agritech.connect.farms.internal.repository.FarmQueries;
import lk.agritech.connect.farms.internal.repository.PlotQueries;
import lk.agritech.connect.farms.internal.web.dto.CreatePlotRequest;
import lk.agritech.connect.farms.internal.web.dto.Measurements;
import lk.agritech.connect.farms.internal.web.dto.PlotChangeResponse;
import lk.agritech.connect.farms.internal.web.dto.PlotResponse;
import lk.agritech.connect.farms.internal.web.dto.SaveLocation;
import lk.agritech.connect.farms.internal.web.dto.UpdatePlotRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer's plots (ATC-010). Every method works only on the plots of the given owner's
 * farms: a plot or farm of someone else is "not found" (404). The area is saved as
 * entered and also in square metres, or calculated from a length and a width (ATC-012).
 * Removing a plot archives it, because crop records will point to it.
 */
@Service
public class PlotService {

	private final PlotQueries plots;

	private final FarmQueries farms;

	private final PlotAuditTrail audit;

	private final PlotHistory history;

	PlotService(PlotQueries plots, FarmQueries farms, PlotAuditTrail audit, PlotHistory history) {
		this.plots = plots;
		this.farms = farms;
		this.audit = audit;
		this.history = history;
	}

	/**
	 * @param farmId only the plots of this farm, or all the owner's plots when null
	 * @throws NotFoundException when the farm is not this owner's
	 */
	@Transactional(readOnly = true)
	public List<PlotResponse> list(long ownerId, Long farmId) {
		if (farmId == null) {
			return this.plots.list(ownerId).stream().map(PlotService::toResponse).toList();
		}
		if (this.farms.find(farmId, ownerId).isEmpty()) {
			throw new NotFoundException("Farm");
		}
		return this.plots.listForFarm(farmId, ownerId).stream().map(PlotService::toResponse).toList();
	}

	@Transactional(readOnly = true)
	public PlotResponse get(long plotId, long ownerId) {
		return this.plots.find(plotId, ownerId).map(PlotService::toResponse).orElseThrow(PlotService::notFound);
	}

	/**
	 * @throws NotFoundException when the farm is not this owner's (404)
	 * @throws InvalidInputException when the unit is not a land area unit (400)
	 * @throws ConflictException when the farm already has a plot with this name (409)
	 */
	@Transactional
	public PlotResponse create(long ownerId, CreatePlotRequest request) {
		if (this.farms.find(request.farmId(), ownerId).isEmpty()) {
			throw new NotFoundException("Farm");
		}
		UpdatePlotRequest details = request.details();
		PlotQueries.Unit unit = areaUnit(details.areaUnitCode(), null);
		long plotId = this.plots.insert(request.farmId(), values(details, unit))
			.orElseThrow(() -> nameTaken(details.name()));
		this.history.added(plotId, ownerId);
		return get(plotId, ownerId);
	}

	/**
	 * @throws NotFoundException when the plot is not this owner's or is archived (404)
	 * @throws InvalidInputException when the unit is not a land area unit (400)
	 * @throws ConflictException when another plot on the farm has the new name (409)
	 */
	@Transactional
	public PlotResponse update(long plotId, long ownerId, UpdatePlotRequest request) {
		// A plot may keep a unit that was deactivated later; a new choice must be active
		PlotResponse before = get(plotId, ownerId);
		PlotQueries.Unit unit = areaUnit(request.areaUnitCode(), before.areaUnitCode());
		boolean changed;
		try {
			changed = this.plots.update(plotId, ownerId, values(request, unit));
		}
		catch (DuplicateKeyException ex) {
			throw nameTaken(request.name());
		}
		if (!changed) {
			throw notFound();
		}
		PlotResponse after = get(plotId, ownerId);
		this.audit.changed(before, after, ownerId);
		this.history.changed(before, after, ownerId);
		return after;
	}

	/**
	 * @throws NotFoundException when the plot is not this owner's or already archived
	 */
	@Transactional
	public void archive(long plotId, long ownerId) {
		PlotResponse plot = get(plotId, ownerId);
		if (!this.plots.archive(plotId, ownerId)) {
			throw notFound();
		}
		this.audit.archived(plot, ownerId);
		this.history.removed(plotId, ownerId);
	}

	/**
	 * The history of one plot (ATC-015), newest first.
	 * @throws NotFoundException when the plot is not this owner's or is archived (404)
	 */
	@Transactional(readOnly = true)
	public List<PlotChangeResponse> changes(long plotId, long ownerId) {
		get(plotId, ownerId);
		return this.history.list(plotId);
	}

	/**
	 * The area as the farmer gave it, or calculated from the length and width (ATC-012).
	 * @throws InvalidInputException when there is no area, or two, or it does not fit the
	 * unit
	 */
	private static PlotQueries.PlotValues values(UpdatePlotRequest request, PlotQueries.Unit unit) {
		SaveLocation place = request.location();
		PlotLocation location = (place != null) ? PlotLocation.of(place.latitude(), place.longitude()) : null;
		PlotConditions conditions = (request.conditions() != null) ? request.conditions() : PlotConditions.UNKNOWN;
		Measurements measured = request.measurements();
		if (measured == null) {
			if (request.areaValue() == null) {
				throw invalid("areaValue", UpdatePlotRequest.AREA_NEEDED);
			}
			return new PlotQueries.PlotValues(request.name(), request.areaValue(), unit.id(),
					squareMetres(request, unit), null, location, conditions);
		}
		if (request.areaValue() != null) {
			throw invalid("areaValue", "Give the area, or the length and width, not both.");
		}
		BigDecimal squareMetres = AreaRules.toSquareMetres(measured.length(), measured.width(), measured.unit());
		BigDecimal area = AreaRules.fromSquareMetres(squareMetres, unit.toBaseFactor());
		if (squareMetres.signum() <= 0 || area.signum() <= 0) {
			throw invalid("areaUnitCode", "This area is too small for the unit. Choose a smaller unit.");
		}
		if (area.compareTo(new BigDecimal(UpdatePlotRequest.MAX_AREA)) > 0) {
			throw invalid("areaUnitCode", "This area is too large for the unit. Choose a larger unit.");
		}
		return new PlotQueries.PlotValues(request.name(), area, unit.id(), squareMetres,
				new PlotQueries.Rectangle(measured.length(), measured.width(), measured.unit()), location, conditions);
	}

	private static InvalidInputException invalid(String field, String message) {
		return new InvalidInputException(List.of(new InvalidField(field, message)));
	}

	/**
	 * @param currentCode the unit the plot has now, which stays allowed even if
	 * deactivated
	 */
	private PlotQueries.Unit areaUnit(String code, String currentCode) {
		return this.plots.findUnit(code)
			.filter((unit) -> AreaRules.AREA_KIND.equals(unit.kind()))
			.filter((unit) -> unit.active() || unit.code().equals(currentCode))
			.orElseThrow(() -> invalid("areaUnitCode", UpdatePlotRequest.UNIT_NEEDED));
	}

	/**
	 * @throws InvalidInputException when the area is less than 0.01 square metres
	 */
	private static BigDecimal squareMetres(UpdatePlotRequest request, PlotQueries.Unit unit) {
		BigDecimal squareMetres = AreaRules.toSquareMetres(request.areaValue(), unit.toBaseFactor());
		if (squareMetres.signum() <= 0) {
			throw invalid("areaValue", "This area is too small. Check the number and the unit.");
		}
		return squareMetres;
	}

	static PlotResponse toResponse(PlotQueries.PlotRow row) {
		PlotQueries.Rectangle rectangle = row.rectangle();
		AreaMethod method = (rectangle != null) ? AreaMethod.LENGTH_WIDTH : AreaMethod.ENTERED;
		Measurements measurements = (rectangle != null)
				? new Measurements(rectangle.length(), rectangle.width(), rectangle.unit()) : null;
		return new PlotResponse(row.id(), row.farmId(), row.name(), row.areaValue(), row.areaUnitCode(), row.areaSqM(),
				method, measurements, row.location(), row.conditions());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Plot");
	}

	private static ConflictException nameTaken(String name) {
		return new ConflictException("This farm already has a plot called '" + name + "'. Use another name.");
	}

}
