package lk.agritech.connect.crops.internal.web.dto;

import jakarta.validation.constraints.NotNull;
import lk.agritech.connect.crops.internal.domain.CropStage;

/**
 * Moves a crop cycle to another stage (ATC-017). The server saves the date.
 *
 * @param stage the new stage
 */
public record ChangeStageRequest(@NotNull(message = "Choose the stage.") CropStage stage) {

}
