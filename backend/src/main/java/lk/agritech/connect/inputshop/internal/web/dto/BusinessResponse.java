package lk.agritech.connect.inputshop.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

@Schema(description = "The business as an administrator approved it.")
public record BusinessResponse(String name, TranslatedNames district) {

}
