package lk.agritech.connect.farms.internal.service;

import java.math.BigDecimal;
import java.util.List;

import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.internal.domain.AreaRules;
import lk.agritech.connect.farms.internal.repository.FarmQueries;
import lk.agritech.connect.farms.internal.repository.PlotQueries;
import lk.agritech.connect.farms.internal.web.dto.CreatePlotRequest;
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
 * entered and also in square metres. Removing a plot archives it, because crop records
 * will point to it.
 */
@Service
public class PlotService {

	private final PlotQueries plots;

	private final FarmQueries farms;

	PlotService(PlotQueries plots, FarmQueries farms) {
		this.plots = plots;
		this.farms = farms;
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
		PlotQueries.Unit unit = areaUnit(request.areaUnitCode(), get(plotId, ownerId).areaUnitCode());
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
		return get(plotId, ownerId);
	}

	/**
	 * @throws NotFoundException when the plot is not this owner's or already archived
	 */
	@Transactional
	public void archive(long plotId, long ownerId) {
		if (!this.plots.archive(plotId, ownerId)) {
			throw notFound();
		}
	}

	private static PlotQueries.PlotValues values(UpdatePlotRequest request, PlotQueries.Unit unit) {
		SaveLocation location = request.location();
		return new PlotQueries.PlotValues(request.name(), request.areaValue(), unit.id(), squareMetres(request, unit),
				(location != null) ? PlotLocation.of(location.latitude(), location.longitude()) : null);
	}

	/**
	 * @param currentCode the unit the plot has now, which stays allowed even if
	 * deactivated
	 */
	private PlotQueries.Unit areaUnit(String code, String currentCode) {
		return this.plots.findUnit(code)
			.filter((unit) -> AreaRules.AREA_KIND.equals(unit.kind()))
			.filter((unit) -> unit.active() || unit.code().equals(currentCode))
			.orElseThrow(() -> new InvalidInputException(
					List.of(new InvalidField("areaUnitCode", UpdatePlotRequest.UNIT_NEEDED))));
	}

	/**
	 * @throws InvalidInputException when the area is less than 0.01 square metres
	 */
	private static BigDecimal squareMetres(UpdatePlotRequest request, PlotQueries.Unit unit) {
		BigDecimal squareMetres = AreaRules.toSquareMetres(request.areaValue(), unit.toBaseFactor());
		if (squareMetres.signum() <= 0) {
			throw new InvalidInputException(List
				.of(new InvalidField("areaValue", "This area is too small. Check the " + "number and the unit.")));
		}
		return squareMetres;
	}

	static PlotResponse toResponse(PlotQueries.PlotRow row) {
		return new PlotResponse(row.id(), row.farmId(), row.name(), row.areaValue(), row.areaUnitCode(), row.areaSqM(),
				row.location());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Plot");
	}

	private static ConflictException nameTaken(String name) {
		return new ConflictException("This farm already has a plot called '" + name + "'. Use another name.");
	}

}
