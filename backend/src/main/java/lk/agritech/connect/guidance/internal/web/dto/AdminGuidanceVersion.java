package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.guidance.internal.domain.ArticleStatus;
import lk.agritech.connect.guidance.internal.domain.GuidanceLanguage;

/** One language version of an article, for administrators (ATC-046). */
@Schema(description = "One language version of an article, in any status.")
public record AdminGuidanceVersion(long id, GuidanceLanguage language, ArticleStatus status) {

}
