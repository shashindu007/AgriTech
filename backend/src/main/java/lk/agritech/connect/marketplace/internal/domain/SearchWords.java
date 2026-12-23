package lk.agritech.connect.marketplace.internal.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * What a buyer typed in the produce search, split into words (ATC-057). A listing matches
 * when every word is found in its crop or variety name.
 *
 * @param patterns each word as a LIKE pattern that finds it anywhere in a name
 * @param similar the same words for the search that allows small typing mistakes; empty
 * text when a word is too short or not in English letters, so it must match exactly
 */
public record SearchWords(List<String> patterns, List<String> similar) {

	/** Joins Sinhala letters. The same word is often typed without it. */
	private static final String ZERO_WIDTH_JOINER = "\u200D";

	/** Commas too: a buyer may type "beans, green". */
	private static final Pattern BETWEEN_WORDS = Pattern.compile("[\\s\\p{Cntrl},]+");

	/** With fewer letters, too many other words look similar. */
	private static final Pattern CAN_HAVE_MISTAKES = Pattern.compile("[A-Za-z]{4,}");

	/** No text gives no words, and that matches every listing. */
	public static SearchWords of(String text) {
		String clean = (text != null) ? Normalizer.normalize(text, Normalizer.Form.NFC).replace(ZERO_WIDTH_JOINER, "")
				: "";
		List<String> words = Stream.of(BETWEEN_WORDS.split(clean)).filter((word) -> !word.isEmpty()).toList();
		return new SearchWords(words.stream().map((word) -> "%" + escape(word) + "%").toList(),
				words.stream().map((word) -> CAN_HAVE_MISTAKES.matcher(word).matches() ? word : "").toList());
	}

	/** % and _ have a meaning in LIKE, but a buyer means the letters. */
	private static String escape(String word) {
		return word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

}
