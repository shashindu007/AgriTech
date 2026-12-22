package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;

/** One published language version of an article, to switch to (ATC-046). */
@Schema(description = "One published language version of an article.")
public record GuidanceVersion(long id, GuidanceLanguage language) {

}
