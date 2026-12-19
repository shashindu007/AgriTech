package lk.agritech.connect.crops;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * What an administrator enters to add or change a crop (ATC-098). The input is checked in
 * the controller before it gets here.
 *
 * @param names English and Sinhala names are required, Tamil is optional
 * @param category kind of crop
 * @param defaultUnitId unit used by default, or {@code null}
 */
public record CropDetails(TranslatedNames names, CropCategory category, Short defaultUnitId) {

}
