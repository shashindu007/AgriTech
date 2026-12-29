package lk.agritech.connect.crops.internal.service;

import java.util.Collection;
import java.util.List;

import lk.agritech.connect.crops.CropYield;
import lk.agritech.connect.crops.CropYieldsApi;
import lk.agritech.connect.crops.internal.repository.YieldQueries;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Answers finance about expected and actual harvests ({@link CropYieldsApi}). */
@Service
class CropYieldService implements CropYieldsApi {

	private final YieldQueries yields;

	CropYieldService(YieldQueries yields) {
		this.yields = yields;
	}

	@Override
	@Transactional(readOnly = true)
	public List<CropYield> findYieldsOnPlots(Collection<Long> plotIds) {
		return this.yields.findOnPlots(plotIds);
	}

}
