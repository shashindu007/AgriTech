package lk.agritech.connect.shared.masterdata;

/**
 * The name of a list item in the three languages (ATC-098). English is required; Sinhala
 * and Tamil may be empty until they are translated.
 */
public record TranslatedNames(String nameEn, String nameSi, String nameTa) {

}
