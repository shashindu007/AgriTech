package lk.agritech.connect.prices;

import java.util.List;

import lk.agritech.connect.prices.internal.domain.PriceCsv;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reading the text of a price file (ATC-051) into lines of values.
 */
class PriceCsvTests {

	@Test
	void splitsValuesByCommaAndTrimsThem() {
		List<PriceCsv.Line> lines = PriceCsv.read("Beans , Green,Dambulla DEC\n");

		assertThat(lines).singleElement().satisfies((line) -> {
			assertThat(line.number()).isEqualTo(1);
			assertThat(line.values()).containsExactly("Beans", "Green", "Dambulla DEC");
			assertThat(line.brokenQuotes()).isFalse();
		});
	}

	@Test
	void keepsEmptyValues() {
		assertThat(PriceCsv.read("Beans,,Dambulla DEC,").getFirst().values()).containsExactly("Beans", "",
				"Dambulla DEC", "");
	}

	@Test
	void valueInQuotesMayHaveCommasAndQuotes() {
		List<String> values = PriceCsv.read("\"Dambulla, DEC\",\"The \"\"big\"\" one\"").getFirst().values();

		assertThat(values).containsExactly("Dambulla, DEC", "The \"big\" one");
	}

	@Test
	void skipsEmptyLinesButKeepsTheRealLineNumbers() {
		List<PriceCsv.Line> lines = PriceCsv.read("header\r\n\r\nfirst\r\n   \r\nsecond\r\n");

		assertThat(lines).extracting(PriceCsv.Line::number).containsExactly(1, 3, 5);
		assertThat(lines.get(2).values()).containsExactly("second");
	}

	@Test
	void readsOldMacLineEnds() {
		assertThat(PriceCsv.read("a\rb")).extracting(PriceCsv.Line::number).containsExactly(1, 2);
	}

	@Test
	void marksALineWithAQuoteThatIsNotClosed() {
		PriceCsv.Line line = PriceCsv.read("\"Dambulla DEC,Beans").getFirst();

		assertThat(line.brokenQuotes()).isTrue();
		assertThat(line.values()).isEmpty();
	}

	@Test
	void emptyTextHasNoLines() {
		assertThat(PriceCsv.read("")).isEmpty();
		assertThat(PriceCsv.read("\n \n")).isEmpty();
	}

}
