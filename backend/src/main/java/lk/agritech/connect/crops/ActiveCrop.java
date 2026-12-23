package lk.agritech.connect.crops;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A crop that is growing now, as other modules see it (ATC-034).
 *
 * @param cycleId the crop cycle ID
 * @param plotId the plot it grows on
 * @param cropId the crop in the crop list
 * @param crop the names of the crop
 * @param stage the stage it is in, for example {@code FLOWERING}
 */
public record ActiveCrop(long cycleId, long plotId, int cropId, TranslatedNames crop, String stage) {

}
