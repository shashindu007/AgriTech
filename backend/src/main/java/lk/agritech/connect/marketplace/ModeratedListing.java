package lk.agritech.connect.marketplace;

import java.math.BigDecimal;
import java.util.List;

import lk.agritech.connect.shared.masterdata.TranslatedNames;

/**
 * A listing for an administrator screen. It says who sells it, so never show it to
 * buyers.
 *
 * @param variety may be null
 * @param askingPricePerUnit may be null
 * @param status for example {@code ACTIVE} or {@code HIDDEN}
 * @param photoIds the files of its photos, the first one shown first
 */
public record ModeratedListing(long id, long sellerId, TranslatedNames crop, TranslatedNames variety,
		TranslatedNames district, BigDecimal quantityAvailable, TranslatedNames unit, BigDecimal askingPricePerUnit,
		String status, List<Long> photoIds) {

	/** Whether an administrator can hide it now. */
	public boolean canBeHidden() {
		return "ACTIVE".equals(this.status) || "PAUSED".equals(this.status);
	}

	/**
	 * Whether an administrator can remove it now. Also a sold out one: a cancelled order
	 * would open it again.
	 */
	public boolean canBeRemoved() {
		return canBeHidden() || isHidden() || "SOLD_OUT".equals(this.status);
	}

	/** Whether an administrator took it off the market, for now or for good. */
	public boolean isTakenDown() {
		return isHidden() || "REMOVED".equals(this.status);
	}

	public boolean isHidden() {
		return "HIDDEN".equals(this.status);
	}

}
