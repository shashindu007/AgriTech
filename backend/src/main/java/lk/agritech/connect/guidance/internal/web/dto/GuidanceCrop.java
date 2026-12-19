package lk.agritech.connect.guidance.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The crop an article is for. */
public record GuidanceCrop(int id, String nameEn, @Schema(nullable = true) String nameSi,
		@Schema(nullable = true) String nameTa) {

}
