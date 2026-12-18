package lk.agritech.connect.guidance.internal.web.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Where the advice comes from (ATC-040), for example the Department of Agriculture.
 *
 * @param url a link to the original, when there is one
 * @param publishedOn when the source published it, when known
 */
public record GuidanceSource(String name, @Schema(nullable = true) String url,
		@Schema(nullable = true) LocalDate publishedOn) {

}
