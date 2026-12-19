package lk.agritech.connect.prices;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lk.agritech.connect.prices.internal.domain.NewPrice;
import lk.agritech.connect.prices.internal.domain.PriceCsv;
import lk.agritech.connect.prices.internal.domain.PriceImportRules;
import lk.agritech.connect.prices.internal.domain.PriceKey;
import lk.agritech.connect.prices.internal.domain.PriceLookup;
import lk.agritech.connect.prices.internal.domain.PriceRowError;
import lk.agritech.connect.prices.internal.domain.PriceType;
import lk.agritech.connect.prices.internal.domain.RowProblem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The checks on each row of an admin price file (ATC-051). No database: the crops,
 * markets and units are made up here. Made-up prices only (docs/rules/README.md).
 */
class PriceImportRulesTests {

	private static final int BEANS = 3;

	private static final int CARROT = 4;

	private static final int GREEN = 30;

	private static final int DAMBULLA = 2;

	private static final short KG = 5;

	private static final PriceLookup.Unit KILOGRAM = new PriceLookup.Unit(KG, "KG", "WEIGHT");

	private static final PriceLookup.Unit ACRE = new PriceLookup.Unit((short) 1, "ACRE", "AREA");

	/** Carrot at Dambulla, retail, is already saved for this report. */
	private final PriceLookup lookup = new PriceLookup(Map.of("beans", BEANS, "carrot", CARROT),
			Map.of(BEANS, Map.of("green", GREEN)), Map.of("dambulla dec", DAMBULLA),
			Map.of("kg", KILOGRAM, "kilogram", KILOGRAM, "acre", ACRE),
			Set.of(new PriceKey(CARROT, null, DAMBULLA, PriceType.RETAIL)));

	private final PriceImportRules rules = new PriceImportRules(this.lookup);

	@Test
	void acceptsTheHeaderInAnyCase() {
		assertThat(
				PriceImportRules.isHeader(line(1, "crop,variety,market,price_type,unit,price_min,price_max,price_avg")))
			.isTrue();
		assertThat(PriceImportRules
			.isHeader(line(1, " Crop,VARIETY,Market,Price_Type,unit,price_min,price_max,price_avg"))).isTrue();
	}

	@Test
	void acceptsTheHeaderWithEmptyValuesAtTheEnd() {
		assertThat(PriceImportRules
			.isHeader(line(1, "crop,variety,market,price_type,unit,price_min,price_max,price_avg,,"))).isTrue();
		assertThat(PriceImportRules
			.isHeader(line(1, "crop,variety,market,price_type,unit,price_min,price_max,price_avg, , "))).isTrue();
	}

	@Test
	void rejectsAHeaderWithAnExtraColumn() {
		assertThat(PriceImportRules
			.isHeader(line(1, "crop,variety,market,price_type,unit,price_min,price_max,price_avg,notes"))).isFalse();
		assertThat(PriceImportRules.isHeader(line(1, "crop,variety,market,price_type,unit,price_min,price_max,,")))
			.isFalse();
	}

	@Test
	void rejectsAWrongHeader() {
		assertThat(PriceImportRules.isHeader(line(1, "crop,market,price"))).isFalse();
		assertThat(PriceImportRules.isHeader(line(1, "Beans,Green,Dambulla DEC,WHOLESALE,KG,360,400,380"))).isFalse();
		assertThat(PriceImportRules.isHeader(new PriceCsv.Line(1, List.of(), true))).isFalse();
	}

	@Test
	void aGoodRowBecomesAPriceWithTheIdsOfItsNames() {
		PriceImportRules.Result result = check("Beans,Green,Dambulla DEC,WHOLESALE,KG,360,400.50,380.25");

		assertThat(result.errors()).isEmpty();
		assertThat(result.rejectedRows()).isZero();
		assertThat(result.good()).singleElement()
			.isEqualTo(new NewPrice(2, BEANS, GREEN, DAMBULLA, PriceType.WHOLESALE, KG, new BigDecimal("360"),
					new BigDecimal("400.50"), new BigDecimal("380.25")));
	}

	@Test
	void namesAndCodesMatchInAnyCaseAndTheUnitByItsName() {
		PriceImportRules.Result result = check(" BEANS , green ,dambulla dec,wholesale,Kilogram,,,380");

		assertThat(result.errors()).isEmpty();
		assertThat(result.good()).singleElement().satisfies((price) -> {
			assertThat(price.varietyId()).isEqualTo(GREEN);
			assertThat(price.unitId()).isEqualTo(KG);
		});
	}

	@Test
	void varietyAndTwoOfTheThreePricesMayBeEmpty() {
		PriceImportRules.Result result = check("Beans,,Dambulla DEC,PRODUCER,KG,,,300");

		assertThat(result.good()).singleElement().satisfies((price) -> {
			assertThat(price.varietyId()).isNull();
			assertThat(price.minLkr()).isNull();
			assertThat(price.maxLkr()).isNull();
			assertThat(price.avgLkr()).isEqualByComparingTo("300");
		});
	}

	@Test
	void emptyValuesAtTheEndOfALineAreIgnored() {
		assertThat(check("Beans,,Dambulla DEC,RETAIL,KG,,,300,,,").good()).hasSize(1);
	}

	@Test
	void reportsALineWithTheWrongNumberOfValues() {
		PriceRowError error = onlyError(check("Beans,Dambulla DEC,380"));

		assertThat(error.problem()).isEqualTo(RowProblem.WRONG_COLUMN_COUNT);
		assertThat(error.column()).isNull();
		assertThat(error.message()).startsWith("This line has 3 values, but it needs 8");
	}

	@Test
	void reportsBrokenQuotes() {
		PriceImportRules.Result result = this.rules.check(List.of(new PriceCsv.Line(2, List.of(), true)));

		assertThat(onlyError(result).problem()).isEqualTo(RowProblem.BROKEN_QUOTES);
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			,Green,Dambulla DEC,WHOLESALE,KG,,,380   | crop       | MISSING_VALUE
			Bens,,Dambulla DEC,WHOLESALE,KG,,,380    | crop       | UNKNOWN_CROP
			Beans,Red,Dambulla DEC,WHOLESALE,KG,,,380 | variety   | UNKNOWN_VARIETY
			Carrot,Green,Dambulla DEC,RETAIL,KG,,,380 | variety   | UNKNOWN_VARIETY
			Beans,,,WHOLESALE,KG,,,380               | market     | MISSING_VALUE
			Beans,,Dambula,WHOLESALE,KG,,,380        | market     | UNKNOWN_MARKET
			Beans,,Dambulla DEC,,KG,,,380            | price_type | MISSING_VALUE
			Beans,,Dambulla DEC,FARM_GATE,KG,,,380   | price_type | UNKNOWN_PRICE_TYPE
			Beans,,Dambulla DEC,WHOLESALE,,,,380     | unit       | MISSING_VALUE
			Beans,,Dambulla DEC,WHOLESALE,BOX,,,380  | unit       | UNKNOWN_UNIT
			Beans,,Dambulla DEC,WHOLESALE,ACRE,,,380 | unit       | UNIT_NOT_FOR_PRICES
			Beans,,Dambulla DEC,WHOLESALE,KG,abc,,380 | price_min | PRICE_NOT_A_NUMBER
			Beans,,Dambulla DEC,WHOLESALE,KG,,1 250,  | price_max | PRICE_NOT_A_NUMBER
			Beans,,Dambulla DEC,WHOLESALE,KG,,,380.555 | price_avg | PRICE_NOT_A_NUMBER
			Beans,,Dambulla DEC,WHOLESALE,KG,,,Rs 380 | price_avg | PRICE_NOT_A_NUMBER
			Beans,,Dambulla DEC,WHOLESALE,KG,-5,,380  | price_min | PRICE_NOT_ABOVE_ZERO
			Beans,,Dambulla DEC,WHOLESALE,KG,0,,380   | price_min | PRICE_NOT_ABOVE_ZERO
			Beans,,Dambulla DEC,WHOLESALE,KG,,0.00,   | price_max | PRICE_NOT_ABOVE_ZERO
			Beans,,Dambulla DEC,WHOLESALE,KG,,,12345678901 | price_avg | PRICE_TOO_LARGE
			Beans,,Dambulla DEC,WHOLESALE,KG,400,360,  | price_min | MIN_ABOVE_MAX
			Beans,,Dambulla DEC,WHOLESALE,KG,360,400,420 | price_avg | AVERAGE_OUTSIDE_RANGE
			Beans,,Dambulla DEC,WHOLESALE,KG,360,,350 | price_avg | AVERAGE_OUTSIDE_RANGE
			Beans,,Dambulla DEC,WHOLESALE,KG,,400,410 | price_avg | AVERAGE_OUTSIDE_RANGE
			""")
	void rejectsARowWithOneProblem(String row, String column, RowProblem problem) {
		PriceImportRules.Result result = check(row);

		assertThat(result.good()).isEmpty();
		assertThat(result.rejectedRows()).isOne();
		PriceRowError error = onlyError(result);
		assertThat(error.line()).isEqualTo(2);
		assertThat(error.column()).isEqualTo(column);
		assertThat(error.problem()).isEqualTo(problem);
		assertThat(error.message()).isNotBlank();
	}

	@Test
	void aRowWithoutAnyPriceIsRejected() {
		PriceRowError error = onlyError(check("Beans,,Dambulla DEC,WHOLESALE,KG,,,"));

		assertThat(error.problem()).isEqualTo(RowProblem.NO_PRICE);
		assertThat(error.message()).isEqualTo("Enter at least one price: lowest, highest or average.");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0.01", "0.5", "9999999999.99" })
	void acceptsEdgePrices(String price) {
		assertThat(check("Beans,,Dambulla DEC,WHOLESALE,KG,,," + price).good()).hasSize(1);
	}

	@Test
	void reportsEveryProblemOfARowAtOnce() {
		PriceImportRules.Result result = check("Bens,,Dambula,FARM_GATE,ACRE,abc,,");

		assertThat(result.rejectedRows()).isOne();
		assertThat(result.errors()).extracting(PriceRowError::problem)
			.containsExactly(RowProblem.UNKNOWN_CROP, RowProblem.UNKNOWN_MARKET, RowProblem.UNKNOWN_PRICE_TYPE,
					RowProblem.UNIT_NOT_FOR_PRICES, RowProblem.PRICE_NOT_A_NUMBER);
		assertThat(result.errors()).extracting(PriceRowError::line).containsOnly(2);
	}

	@Test
	void theSamePriceTwiceInOneFileKeepsOnlyTheFirst() {
		PriceImportRules.Result result = this.rules
			.check(List.of(line(2, "Beans,Green,Dambulla DEC,WHOLESALE,KG,,,380"),
					line(3, "Beans,,Dambulla DEC,WHOLESALE,KG,,,370"),
					line(4, "beans,GREEN,Dambulla DEC,wholesale,KG,,,390")));

		assertThat(result.good()).extracting(NewPrice::line).containsExactly(2, 3);
		PriceRowError error = onlyError(result);
		assertThat(error.line()).isEqualTo(4);
		assertThat(error.problem()).isEqualTo(RowProblem.DUPLICATE_IN_FILE);
		assertThat(error.message()).startsWith("Line 2 already has a price");
	}

	@Test
	void aPriceAlreadySavedForThisReportIsRejected() {
		PriceImportRules.Result result = check("Carrot,,Dambulla DEC,RETAIL,KG,,,200");

		assertThat(result.good()).isEmpty();
		assertThat(onlyError(result).problem()).isEqualTo(RowProblem.ALREADY_SAVED);
	}

	@Test
	void goodRowsAreKeptWhenOtherRowsAreBad() {
		PriceImportRules.Result result = this.rules.check(List.of(line(2, "Beans,,Dambulla DEC,WHOLESALE,KG,,,380"),
				line(3, "Bens,,Dambulla DEC,WHOLESALE,KG,,,380"), line(5, "Carrot,,Dambulla DEC,WHOLESALE,KG,,,200")));

		assertThat(result.good()).extracting(NewPrice::line).containsExactly(2, 5);
		assertThat(result.rejectedRows()).isOne();
		assertThat(onlyError(result).line()).isEqualTo(3);
	}

	@Test
	void longValuesAreCutInMessages() {
		String longName = "x".repeat(100);

		String message = onlyError(check(longName + ",,Dambulla DEC,WHOLESALE,KG,,,380")).message();

		assertThat(message).contains("x".repeat(40) + "...'").doesNotContain("x".repeat(41));
	}

	@Test
	void errorAsTextStartsWithItsLine() {
		assertThat(PriceImportRules.alreadySaved(7).asText()).startsWith("Line 7: This price is already saved");
	}

	/** Checks one row, on line 2 under the header. */
	private PriceImportRules.Result check(String row) {
		return this.rules.check(List.of(line(2, row)));
	}

	private static PriceCsv.Line line(int number, String text) {
		PriceCsv.Line read = PriceCsv.read(text).getFirst();
		return new PriceCsv.Line(number, read.values(), read.brokenQuotes());
	}

	private static PriceRowError onlyError(PriceImportRules.Result result) {
		assertThat(result.errors()).hasSize(1);
		return result.errors().getFirst();
	}

}
