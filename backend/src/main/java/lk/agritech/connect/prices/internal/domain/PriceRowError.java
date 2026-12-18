package lk.agritech.connect.prices.internal.domain;

/**
 * One rejected row of a price file.
 *
 * @param line line number in the file as the admin sees it in a spreadsheet (the header
 * is line 1)
 * @param column the column with the problem, for example {@code market}; {@code null}
 * when it is about the whole row
 * @param problem what is wrong, for the website to translate
 * @param message what is wrong in simple English, and how to fix it
 */
public record PriceRowError(int line, String column, RowProblem problem, String message) {

	/** The error as one line of text, for the import's {@code error_message}. */
	public String asText() {
		return "Line " + this.line + ": " + this.message;
	}

}
