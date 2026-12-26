package lk.agritech.connect.finance.internal.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lk.agritech.connect.finance.internal.repository.IncomeQueries;
import lk.agritech.connect.finance.internal.repository.IncomeQueries.Income;
import lk.agritech.connect.finance.internal.repository.IncomeQueries.IncomeRow;
import lk.agritech.connect.finance.internal.web.dto.CycleCostsResponse;
import lk.agritech.connect.finance.internal.web.dto.IncomeResponse;
import lk.agritech.connect.finance.internal.web.dto.RecordIncomeRequest;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The money a farmer received (ATC-027), from produce sales and other farm income. A crop
 * is optional; {@link CostSummaryService} checks that a chosen one is the farmer's own.
 */
@Service
public class IncomeService {

	private static final ZoneId SRI_LANKA = ZoneId.of("Asia/Colombo");

	private final IncomeQueries income;

	private final CostSummaryService cycles;

	IncomeService(IncomeQueries income, CostSummaryService cycles) {
		this.income = income;
		this.cycles = cycles;
	}

	/** All my income, the latest first, also without a crop. */
	@Transactional(readOnly = true)
	public List<IncomeResponse> list(long farmerId) {
		List<IncomeRow> rows = this.income.list(farmerId);
		if (rows.isEmpty()) {
			return List.of();
		}
		Map<Long, CycleCostsResponse> myCycles = this.cycles.list(farmerId)
			.stream()
			.collect(Collectors.toMap(CycleCostsResponse::cropCycleId, Function.identity()));
		return rows.stream()
			.map((row) -> toResponse(row.id(), row.income(), myCycles.get(row.income().cropCycleId())))
			.toList();
	}

	/**
	 * Saves money received. A finished crop is allowed, because produce is often sold
	 * after the harvest.
	 * @throws InvalidInputException when the date is in the future (400)
	 * @throws NotFoundException when the crop cycle is not this farmer's (404)
	 */
	@Transactional
	public IncomeResponse record(long farmerId, RecordIncomeRequest request) {
		if (request.incomeDate().isAfter(LocalDate.now(SRI_LANKA))) {
			throw new InvalidInputException(List
				.of(new InvalidField("incomeDate", "The date cannot be in the future. Choose today or earlier.")));
		}
		CycleCostsResponse cycle = (request.cropCycleId() != null) ? this.cycles.get(request.cropCycleId(), farmerId)
				: null;
		Income received = new Income(request.source(), request.amountLkr(), request.incomeDate(), request.cropCycleId(),
				request.description());
		return toResponse(this.income.insert(farmerId, received), received, cycle);
	}

	/** The cycle is null when no crop was chosen. */
	private static IncomeResponse toResponse(long id, Income income, CycleCostsResponse cycle) {
		return new IncomeResponse(id, income.source(), income.date(), income.amountLkr(), income.cropCycleId(),
				(cycle != null) ? cycle.crop() : null, (cycle != null) ? cycle.plotName() : null, income.description());
	}

}
