package lk.agritech.connect.crops.internal.service;

import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.crops.internal.domain.Amounts;
import lk.agritech.connect.crops.internal.repository.ExpenseQueries;
import lk.agritech.connect.crops.internal.repository.ExpenseQueries.Expense;
import lk.agritech.connect.crops.internal.repository.ExpenseQueries.ExpenseRow;
import lk.agritech.connect.crops.internal.web.dto.ExpenseResponse;
import lk.agritech.connect.crops.internal.web.dto.RecordExpenseRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.error.NotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The money a farmer spent on a crop cycle (ATC-020). {@link CropCycleService} checks
 * that the cycle is the farmer's own: one of someone else is "not found" (404).
 */
@Service
public class ExpenseService {

	private final CropCycleService cycles;

	private final ExpenseQueries expenses;

	ExpenseService(CropCycleService cycles, ExpenseQueries expenses) {
		this.cycles = cycles;
		this.expenses = expenses;
	}

	/**
	 * Every cost of a cycle, the latest first, also the ones saved with a fertilizer
	 * record (ATC-019). Also for a finished cycle.
	 * @throws NotFoundException when the cycle is not this owner's
	 */
	@Transactional(readOnly = true)
	public List<ExpenseResponse> list(long cycleId, long ownerId) {
		this.cycles.getForReading(cycleId, ownerId);
		return this.expenses.list(cycleId).stream().map(ExpenseService::toResponse).toList();
	}

	/**
	 * Saves a cost of an active cycle.
	 * @throws NotFoundException when the cycle is not this owner's (404)
	 * @throws InvalidInputException when the date or amount do not fit (400)
	 * @throws ConflictException when the cycle is finished (409)
	 */
	@Transactional
	public ExpenseResponse record(long cycleId, long ownerId, RecordExpenseRequest request) {
		this.cycles.get(cycleId, ownerId);
		List<InvalidField> errors = new ArrayList<>();
		RecordChecks.checkDate("expenseDate", request.expenseDate(), errors);
		if (!Amounts.isValidMoney(request.amountLkr())) {
			errors.add(new InvalidField("amountLkr", RecordChecks.BAD_MONEY));
		}
		RecordChecks.throwIfAny(errors);
		Expense expense = new Expense(request.category(), request.amountLkr(), request.expenseDate(),
				request.description());
		long id = this.expenses.insert(cycleId, null, expense)
			.orElseThrow(() -> new ConflictException("This crop cycle is finished, so no cost can be added."));
		return toResponse(this.expenses.get(id));
	}

	static ExpenseResponse toResponse(ExpenseRow row) {
		Expense expense = row.expense();
		return new ExpenseResponse(row.id(), expense.category(), expense.date(), expense.amountLkr(),
				expense.description(), row.productName());
	}

}
