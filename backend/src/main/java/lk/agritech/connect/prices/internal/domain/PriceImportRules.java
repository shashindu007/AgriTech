package lk.agritech.connect.prices.internal.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The checks for each row of a price file (ATC-051). Plain Java with no database, so
 * every rule is unit tested.
 * <p>
 * A row is saved only when every check passes. All problems of a row are reported at
 * once, so the admin can fix the whole line in one go. The whole file is one report: the
 * source and the report date come with the upload, not from the rows.
 */
public final class PriceImportRules {

	/** The header the file must start with, in this order. */
	public static final List<String> COLUMNS = List.of("crop", "variety", "market", "price_type", "unit", "price_min",
			"price_max", "price_avg");

	/**
	 * Rupees with up to 2 decimals, for example {@code 350} or {@code 350.50}. No
	 * thousands separators: in CSV a comma starts a new value.
	 */
	private static final Pattern PRICE = Pattern.compile("\\d+(\\.\\d{1,2})?");

	/** {@code numeric(12,2)} holds at most 10 digits before the point. */
	private static final int MAX_WHOLE_DIGITS = 10;

	/** Long values are cut in messages, so one bad cell cannot fill the screen. */
	private static final int MAX_SHOWN_LENGTH = 40;

	private static final int CROP = 0;

	private static final int VARIETY = 1;

	private static final int MARKET = 2;

	private static final int PRICE_TYPE = 3;

	private static final int UNIT = 4;

	private static final int MIN = 5;

	private static final int MAX = 6;

	private static final int AVG = 7;

	private final PriceLookup lookup;

	public PriceImportRules(PriceLookup lookup) {
		this.lookup = lookup;
	}

	/**
	 * The rows that can be saved and the problems of the others.
	 *
	 * @param good rows that passed every check, in file order
	 * @param errors every problem found, in file order; a row can have more than one
	 * @param rejectedRows how many rows have at least one problem
	 */
	public record Result(List<NewPrice> good, List<PriceRowError> errors, int rejectedRows) {

	}

	/**
	 * True when the line is the expected header (any upper or lower case). Empty values
	 * at the end are ignored, as in the rows.
	 */
	public static boolean isHeader(PriceCsv.Line line) {
		return !line.brokenQuotes()
				&& withoutEmptyEnd(line.values()).stream().map(PriceLookup::normal).toList().equals(COLUMNS);
	}

	/** Checks the rows after the header. */
	public Result check(List<PriceCsv.Line> rows) {
		List<NewPrice> good = new ArrayList<>();
		List<PriceRowError> errors = new ArrayList<>();
		// The first line of each price in this file, to find the same price twice
		Map<PriceKey, Integer> seen = new HashMap<>();
		int rejected = 0;
		for (PriceCsv.Line row : rows) {
			List<PriceRowError> problems = new ArrayList<>();
			NewPrice price = checkRow(row, problems);
			if (price != null) {
				checkNotTwice(price, seen, problems);
			}
			if (problems.isEmpty()) {
				good.add(price);
				seen.put(price.key(), row.number());
			}
			else {
				errors.addAll(problems);
				rejected++;
			}
		}
		return new Result(List.copyOf(good), List.copyOf(errors), rejected);
	}

	/** The price of the row, or {@code null} when a problem was found. */
	private NewPrice checkRow(PriceCsv.Line row, List<PriceRowError> problems) {
		int line = row.number();
		if (row.brokenQuotes()) {
			problems.add(new PriceRowError(line, null, RowProblem.BROKEN_QUOTES,
					"A quote (\") is opened but not closed. Check the quotes on this line."));
			return null;
		}
		List<String> values = withoutEmptyEnd(row.values());
		if (values.size() != COLUMNS.size()) {
			problems.add(new PriceRowError(line, null, RowProblem.WRONG_COLUMN_COUNT, "This line has " + values.size()
					+ " values, but it needs " + COLUMNS.size() + ": " + String.join(", ", COLUMNS) + "."));
			return null;
		}

		Integer cropId = crop(line, values.get(CROP), problems);
		Integer varietyId = variety(line, cropId, values.get(VARIETY), problems);
		Integer marketId = market(line, values.get(MARKET), problems);
		PriceType priceType = priceType(line, values.get(PRICE_TYPE), problems);
		PriceLookup.Unit unit = unit(line, values.get(UNIT), problems);
		int before = problems.size();
		BigDecimal min = price(line, MIN, values.get(MIN), problems);
		BigDecimal max = price(line, MAX, values.get(MAX), problems);
		BigDecimal avg = price(line, AVG, values.get(AVG), problems);
		if (problems.size() == before) {
			checkPricesFit(line, min, max, avg, problems);
		}
		if (!problems.isEmpty()) {
			return null;
		}
		return new NewPrice(line, cropId, varietyId, marketId, priceType, unit.id(), min, max, avg);
	}

	private Integer crop(int line, String value, List<PriceRowError> problems) {
		if (missing(line, CROP, value, problems)) {
			return null;
		}
		Integer id = this.lookup.crop(value);
		if (id == null) {
			problems.add(error(line, CROP, RowProblem.UNKNOWN_CROP,
					"No crop is called " + shown(value) + ". Use the English crop name from the crop list."));
		}
		return id;
	}

	/** The variety is optional. It is checked only when the crop is known. */
	private Integer variety(int line, Integer cropId, String value, List<PriceRowError> problems) {
		if (value.isEmpty() || cropId == null) {
			return null;
		}
		Integer id = this.lookup.variety(cropId, value);
		if (id == null) {
			problems.add(error(line, VARIETY, RowProblem.UNKNOWN_VARIETY, shown(value)
					+ " is not a variety of this crop. Use a variety from the crop list, or leave it empty."));
		}
		return id;
	}

	private Integer market(int line, String value, List<PriceRowError> problems) {
		if (missing(line, MARKET, value, problems)) {
			return null;
		}
		Integer id = this.lookup.market(value);
		if (id == null) {
			problems.add(error(line, MARKET, RowProblem.UNKNOWN_MARKET,
					"No market is called " + shown(value) + ". Use the market name from the market list."));
		}
		return id;
	}

	private static PriceType priceType(int line, String value, List<PriceRowError> problems) {
		if (missing(line, PRICE_TYPE, value, problems)) {
			return null;
		}
		try {
			return PriceType.valueOf(value.toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException ex) {
			problems.add(error(line, PRICE_TYPE, RowProblem.UNKNOWN_PRICE_TYPE,
					shown(value) + " is not a price type. Use WHOLESALE, RETAIL or PRODUCER."));
			return null;
		}
	}

	private PriceLookup.Unit unit(int line, String value, List<PriceRowError> problems) {
		if (missing(line, UNIT, value, problems)) {
			return null;
		}
		PriceLookup.Unit unit = this.lookup.unit(value);
		if (unit == null) {
			problems.add(error(line, UNIT, RowProblem.UNKNOWN_UNIT,
					shown(value) + " is not a unit. Use a unit code such as KG."));
			return null;
		}
		if (!unit.usableForPrices()) {
			problems.add(error(line, UNIT, RowProblem.UNIT_NOT_FOR_PRICES,
					shown(value) + " is an area unit. Give the price per weight, volume or piece, for example KG."));
			return null;
		}
		return unit;
	}

	/**
	 * An empty price is allowed here ({@code null}); at least one price is checked later.
	 */
	private static BigDecimal price(int line, int column, String value, List<PriceRowError> problems) {
		if (value.isEmpty()) {
			return null;
		}
		if (value.startsWith("-")) {
			problems.add(error(line, column, RowProblem.PRICE_NOT_ABOVE_ZERO, "A price must be above 0."));
			return null;
		}
		if (!PRICE.matcher(value).matches()) {
			problems.add(error(line, column, RowProblem.PRICE_NOT_A_NUMBER,
					shown(value) + " is not a price. Write only the rupees as a number, for example 350 or 350.50."));
			return null;
		}
		BigDecimal price = new BigDecimal(value);
		if (price.signum() == 0) {
			problems.add(error(line, column, RowProblem.PRICE_NOT_ABOVE_ZERO, "A price must be above 0."));
			return null;
		}
		if (price.precision() - price.scale() > MAX_WHOLE_DIGITS) {
			problems.add(error(line, column, RowProblem.PRICE_TOO_LARGE, shown(value) + " is too large for a price."));
			return null;
		}
		return price;
	}

	/**
	 * Three prices with their checks, for example the new prices of a correction.
	 *
	 * @param errors every problem found; the prices are {@code null} when there is one
	 */
	public record CheckedPrices(BigDecimal min, BigDecimal max, BigDecimal avg, List<PriceRowError> errors) {

	}

	/**
	 * The same price checks as a row of a file: each price on its own, then the three
	 * together. An empty text is a price that is not given.
	 */
	public static CheckedPrices checkPrices(String min, String max, String avg) {
		List<PriceRowError> problems = new ArrayList<>();
		BigDecimal checkedMin = price(0, MIN, min.strip(), problems);
		BigDecimal checkedMax = price(0, MAX, max.strip(), problems);
		BigDecimal checkedAvg = price(0, AVG, avg.strip(), problems);
		if (problems.isEmpty()) {
			checkPricesFit(0, checkedMin, checkedMax, checkedAvg, problems);
		}
		return problems.isEmpty() ? new CheckedPrices(checkedMin, checkedMax, checkedAvg, List.of())
				: new CheckedPrices(null, null, null, List.copyOf(problems));
	}

	/** The checks between the three prices, once each one is a good number. */
	private static void checkPricesFit(int line, BigDecimal min, BigDecimal max, BigDecimal avg,
			List<PriceRowError> problems) {
		if (min == null && max == null && avg == null) {
			problems.add(new PriceRowError(line, null, RowProblem.NO_PRICE,
					"Enter at least one price: lowest, highest or average."));
			return;
		}
		if (min != null && max != null && min.compareTo(max) > 0) {
			problems.add(error(line, MIN, RowProblem.MIN_ABOVE_MAX,
					"The lowest price is above the highest price. Check the two values."));
			return;
		}
		if (avg != null && ((min != null && avg.compareTo(min) < 0) || (max != null && avg.compareTo(max) > 0))) {
			problems.add(error(line, AVG, RowProblem.AVERAGE_OUTSIDE_RANGE,
					"The average price must be between the lowest and the highest price."));
		}
	}

	/** The same price must not be in the file twice, or saved already for this report. */
	private void checkNotTwice(NewPrice price, Map<PriceKey, Integer> seen, List<PriceRowError> problems) {
		Integer firstLine = seen.get(price.key());
		if (firstLine != null) {
			problems.add(new PriceRowError(price.line(), null, RowProblem.DUPLICATE_IN_FILE, "Line " + firstLine
					+ " already has a price for this crop, variety, market and price type. Keep only one."));
		}
		else if (this.lookup.alreadySaved().contains(price.key())) {
			problems.add(alreadySaved(price.line()));
		}
	}

	/** The error for a price that is already saved for this source and report date. */
	public static PriceRowError alreadySaved(int line) {
		return new PriceRowError(line, null, RowProblem.ALREADY_SAVED,
				"This price is already saved for this source and report date. Remove the line, "
						+ "or correct the saved price instead.");
	}

	private static boolean missing(int line, int column, String value, List<PriceRowError> problems) {
		if (value.isEmpty()) {
			problems.add(error(line, column, RowProblem.MISSING_VALUE,
					"The " + COLUMNS.get(column) + " is empty. Fill it in."));
			return true;
		}
		return false;
	}

	private static PriceRowError error(int line, int column, RowProblem problem, String message) {
		return new PriceRowError(line, COLUMNS.get(column), problem, message);
	}

	/**
	 * Spreadsheets often add empty values at the end of a line. They are ignored, so only
	 * real values are counted.
	 */
	private static List<String> withoutEmptyEnd(List<String> values) {
		int end = values.size();
		while (end > COLUMNS.size() && values.get(end - 1).isEmpty()) {
			end--;
		}
		return values.subList(0, end);
	}

	private static String shown(String value) {
		String text = (value.length() > MAX_SHOWN_LENGTH) ? value.substring(0, MAX_SHOWN_LENGTH) + "..." : value;
		return "'" + text + "'";
	}

}
