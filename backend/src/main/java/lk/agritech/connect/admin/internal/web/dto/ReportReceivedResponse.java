package lk.agritech.connect.admin.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** The confirmation for the user who reported something (ATC-062). */
@Schema(description = "The report was saved for the administrators. It never says who the seller is.")
public record ReportReceivedResponse(long id) {

}
