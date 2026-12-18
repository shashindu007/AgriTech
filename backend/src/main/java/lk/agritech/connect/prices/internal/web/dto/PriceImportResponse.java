package lk.agritech.connect.prices.internal.web.dto;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.prices.internal.domain.ImportStatus;
import lk.agritech.connect.prices.internal.domain.RowProblem;

/**
 * The result of an admin price upload (ATC-051): how many rows were saved and why the
 * others were not.
 *
 * @param importId the saved import, for the import status page (ATC-094)
 * @param status SUCCEEDED when every row was saved, PARTIAL when some were, FAILED when
 * none
 * @param rowsImported prices saved
 * @param rowsRejected rows not saved; a row can have more than one error
 * @param errors the problems, in file order, at most {@code 100}
 * @param errorsNotShown how many more problems there are after the ones in {@code errors}
 */
public record PriceImportResponse(long importId, String sourceCode, LocalDate reportDate, ImportStatus status,
		int rowsImported, int rowsRejected, List<RowError> errors, int errorsNotShown) {

	/**
	 * One problem in the file.
	 *
	 * @param line line number as the spreadsheet shows it (the header is line 1)
	 * @param column the column with the problem, or empty when it is about the whole row
	 * @param problem what is wrong; the website uses it to show the message in the
	 * admin's language
	 * @param message what is wrong in simple English, and how to fix it
	 */
	public record RowError(int line, @Schema(nullable = true) String column, RowProblem problem, String message) {

	}

}
