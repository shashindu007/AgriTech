package lk.agritech.connect.admin.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * An offer, the order it became, and every recorded change of both (ATC-075).
 *
 * @param unit the unit of every quantity in the changes
 * @param changes the oldest first
 */
public record TradeHistoryResponse(long offerId, @Schema(description = "For example ACCEPTED.") String offerStatus,
		@Schema(nullable = true, description = "Null when the offer was not accepted.") Long orderId,
		@Schema(nullable = true, description = "For example COMPLETED.") String orderStatus, long listingId,
		TranslatedNames crop, TranslatedNames unit, Trader farmer, Trader buyer,
		@Schema(description = "The oldest first. Changes from before ATC-075 were not recorded.") List<AuditLogEntryResponse> changes) {

	/**
	 * @param name null for a removed account
	 */
	public record Trader(long id, @Schema(nullable = true) String name) {

	}

}
