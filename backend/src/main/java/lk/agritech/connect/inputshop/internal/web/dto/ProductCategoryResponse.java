package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/** A permitted kind of product (ATC-078). */
@Schema(description = "A permitted kind of product.")
public record ProductCategoryResponse(int id, TranslatedNames name) {

}
