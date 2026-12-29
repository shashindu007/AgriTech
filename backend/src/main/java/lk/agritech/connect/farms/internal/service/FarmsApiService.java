package lk.agritech.connect.farms.internal.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lk.agritech.connect.farms.FarmsApi;
import lk.agritech.connect.farms.OwnedPlot;
import lk.agritech.connect.farms.PlotLocation;
import lk.agritech.connect.farms.PlotOwner;
import lk.agritech.connect.farms.PlotPlace;
import lk.agritech.connect.farms.PlotSummary;
import lk.agritech.connect.farms.internal.repository.PlotQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The answers the farms module gives other modules ({@link FarmsApi}). */
@Service
class FarmsApiService implements FarmsApi {

	private final PlotQueries plots;

	FarmsApiService(PlotQueries plots) {
		this.plots = plots;
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<PlotSummary> findOwnedPlot(long plotId, long ownerId) {
		return this.plots.find(plotId, ownerId).map(FarmsApiService::toSummary);
	}

	@Override
	@Transactional(readOnly = true)
	public List<PlotSummary> findOwnedPlots(long ownerId) {
		return this.plots.list(ownerId).stream().map(FarmsApiService::toSummary).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<OwnedPlot> findOwnedPlotsWithRemoved(long ownerId) {
		return this.plots.listWithArchived(ownerId);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, Short> findPlotDistricts(Collection<Long> plotIds) {
		return this.plots.findDistricts(plotIds);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, PlotLocation> findPlotLocations(Collection<Long> plotIds) {
		return this.plots.findLocations(plotIds);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, PlotPlace> findPlotPlaces(Collection<Long> plotIds) {
		return this.plots.findPlaces(plotIds);
	}

	@Override
	@Transactional(readOnly = true)
	public Map<Long, PlotOwner> findPlotOwners(Collection<Long> plotIds) {
		return this.plots.findOwners(plotIds);
	}

	private static PlotSummary toSummary(PlotQueries.PlotRow row) {
		return new PlotSummary(row.id(), row.farmId(), row.name(), row.areaSqM(), row.districtId());
	}

}
