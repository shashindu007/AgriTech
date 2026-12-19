package lk.agritech.connect.admin.internal.web.dto;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * Turns the names from a request into {@link TranslatedNames}.
 */
final class Names {

	private Names() {
	}

	/**
	 * Removes spaces at the start and end, and turns an empty optional name into
	 * {@code null}, so the database never stores "".
	 */
	static TranslatedNames of(String nameEn, String nameSi, String nameTa) {
		return new TranslatedNames(clean(nameEn), clean(nameSi), clean(nameTa));
	}

	private static String clean(String value) {
		return (value == null || value.isBlank()) ? null : value.strip();
	}

}
