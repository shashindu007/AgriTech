package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A user in a report, for administrators only.
 *
 * @param openOrders orders that are not finished, as farmer or buyer
 */
public record ReportedUserResponse(long id, String fullName, @Schema(nullable = true) String email, List<String> roles,
		boolean suspended, long warnings, long openOrders) {

}
