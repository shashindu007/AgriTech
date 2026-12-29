package lk.agritech.connect.crops.internal.service;

import java.util.Collection;
import java.util.List;

import lk.agritech.connect.crops.ActiveCrop;
import lk.agritech.connect.crops.CropCyclesApi;
import lk.agritech.connect.crops.internal.domain.CycleStatus;
import lk.agritech.connect.crops.internal.repository.CropCycleQueries;
import lk.agritech.connect.crops.internal.repository.CropCycleQueries.CropCycleRow;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The answers the crops module gives other modules ({@link CropCyclesApi}). */
@Service
class CropCyclesApiService implements CropCyclesApi {

	private final CropCycleQueries cycles;

	CropCyclesApiService(CropCycleQueries cycles) {
		this.cycles = cycles;
	}

	@Override
	@Transactional(readOnly = true)
	public List<ActiveCrop> findAllActive() {
		return this.cycles.listActive().stream().map(CropCyclesApiService::toActiveCrop).toList();
	}

	@Override
	@Transactional(readOnly = true)
	public List<ActiveCrop> findActiveOnPlots(Collection<Long> plotIds) {
		return this.cycles.listForPlots(plotIds)
			.stream()
			.filter((cycle) -> cycle.status() == CycleStatus.ACTIVE)
			.map(CropCyclesApiService::toActiveCrop)
			.toList();
	}

	@Override
	@Transactional(readOnly = true)
	public long countActive() {
		return this.cycles.countActive();
	}

	private static ActiveCrop toActiveCrop(CropCycleRow cycle) {
		return new ActiveCrop(cycle.id(), cycle.plotId(), cycle.cropId(), cycle.crop(), cycle.stage().name());
	}

}
