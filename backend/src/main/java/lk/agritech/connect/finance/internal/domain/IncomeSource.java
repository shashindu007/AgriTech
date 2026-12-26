package lk.agritech.connect.finance.internal.domain;

/** Where a farmer's income came from (ATC-027), as in the ER diagram. */
public enum IncomeSource {

	/** Produce that was sold, in this app or somewhere else. */
	SALE,

	/** Any other farm income, for example renting out a machine. */
	OTHER

}
