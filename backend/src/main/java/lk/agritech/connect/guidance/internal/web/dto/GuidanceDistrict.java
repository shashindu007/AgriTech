package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A district an article is meant for (ATC-043).
 *
 * @param nameTa empty until the Tamil name is checked
 */
public record GuidanceDistrict(int id, String nameEn, String nameSi, @Schema(nullable = true) String nameTa) {

}
