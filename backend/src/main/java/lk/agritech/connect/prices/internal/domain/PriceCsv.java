package lk.agritech.connect.prices.internal.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the text of a price file (ATC-051) into lines of values.
 * <p>
 * The file is CSV as Excel and Google Sheets save it: values are split by commas, a value
 * with a comma in it is put in quotes ({@code "Dambulla, DEC"}) and a quote inside quotes
 * is written twice ({@code ""}). Values are trimmed. Empty lines are skipped, but every
 * line keeps its real number, so errors point to the line the admin sees in the
 * spreadsheet.
 * <p>
 * A value cannot run over two lines. Price files never need that, and it keeps each error
 * on one line.
 */
public final class PriceCsv {

	private PriceCsv() {
	}

	/**
	 * One line of the file.
	 *
	 * @param number line number, starting at 1
	 * @param values the trimmed values; empty when {@code brokenQuotes} is true
	 * @param brokenQuotes true when a quote was opened but not closed
	 */
	public record Line(int number, List<String> values, boolean brokenQuotes) {

	}

	/**
	 * The lines of {@code text} that are not empty. Works with Windows and Unix line
	 * ends.
	 */
	public static List<Line> read(String text) {
		List<Line> lines = new ArrayList<>();
		String[] rows = text.split("\r\n|\n|\r", -1);
		for (int index = 0; index < rows.length; index++) {
			if (!rows[index].isBlank()) {
				lines.add(readLine(index + 1, rows[index]));
			}
		}
		return lines;
	}

	private static Line readLine(int number, String row) {
		List<String> values = new ArrayList<>();
		StringBuilder value = new StringBuilder();
		boolean inQuotes = false;
		for (int index = 0; index < row.length(); index++) {
			char current = row.charAt(index);
			if (inQuotes) {
				if (current != '"') {
					value.append(current);
				}
				else if (index + 1 < row.length() && row.charAt(index + 1) == '"') {
					// "" inside quotes is one quote
					value.append('"');
					index++;
				}
				else {
					inQuotes = false;
				}
			}
			else if (current == '"') {
				inQuotes = true;
			}
			else if (current == ',') {
				values.add(value.toString().strip());
				value.setLength(0);
			}
			else {
				value.append(current);
			}
		}
		if (inQuotes) {
			return new Line(number, List.of(), true);
		}
		values.add(value.toString().strip());
		return new Line(number, List.copyOf(values), false);
	}

}
