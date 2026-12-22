package lk.agritech.connect.crops.internal.web.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.crops.internal.domain.CropStage;

/** One step in the life of a crop cycle (ATC-017). */
@Schema(description = "When a crop cycle moved to a stage.")
public record StageChangeResponse(CropStage stage, Instant changedAt) {

}
