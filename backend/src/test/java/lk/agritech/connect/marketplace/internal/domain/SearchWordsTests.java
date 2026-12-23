package lk.agritech.connect.marketplace.internal.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** How the text of a produce search is read (ATC-057). */
class SearchWordsTests {

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = { "", "   ", "\t\n", "\0", ",", " , ," })
	void noTextGivesNoWords(String text) {
		assertThat(SearchWords.of(text).patterns()).isEmpty();
		assertThat(SearchWords.of(text).similar()).isEmpty();
	}

	@Test
	void onlyLongerEnglishWordsMayHaveTypingMistakes() {
		SearchWords words = SearchWords.of("  green bg බෝංචි  A-12345 ");

		assertThat(words.patterns()).containsExactly("%green%", "%bg%", "%බෝංචි%", "%A-12345%");
		assertThat(words.similar()).containsExactly("green", "", "", "");
	}

	@Test
	void commasOnlySeparateWords() {
		assertThat(SearchWords.of("carrot,")).isEqualTo(SearchWords.of("carrot"));
		assertThat(SearchWords.of("green,beans , බෝංචි")).isEqualTo(SearchWords.of("green beans බෝංචි"));
	}

	@Test
	void theSignsOfLikeAreOrdinaryLetters() {
		assertThat(SearchWords.of("5% a_b c\\d").patterns()).containsExactly("%5\\%%", "%a\\_b%", "%c\\\\d%");
	}

	@Test
	void theSameSinhalaWordIsReadTheSameHoweverItIsTyped() {
		// With and without the invisible joiner
		assertThat(SearchWords.of("ශ්\u200Dරී")).isEqualTo(SearchWords.of("ශ්රී"));
		// One vowel sign, or the two parts it is made of
		assertThat(SearchWords.of("\u0D9A\u0DDC")).isEqualTo(SearchWords.of("\u0D9A\u0DD9\u0DCF"));
	}

}
