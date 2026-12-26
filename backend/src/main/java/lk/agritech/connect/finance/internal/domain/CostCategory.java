package lk.agritech.connect.finance.internal.domain;

import java.util.Locale;

/**
 * The kinds of cost a total is split into (ATC-026). The same codes as the crops module's
 * expense categories, which the database checks; each one is a column of the
 * {@code crop_cycle_summary} view.
 */
public enum CostCategory {

	SEED, FERTILIZER, PESTICIDE, LABOUR, MACHINERY, TRANSPORT, WATER, OTHER;

	/** The view's column with this category's total. */
	public String column() {
		return name().toLowerCase(Locale.ROOT) + "_lkr";
	}

}
