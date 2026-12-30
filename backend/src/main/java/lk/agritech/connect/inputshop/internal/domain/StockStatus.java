package lk.agritech.connect.inputshop.internal.domain;

/** What the dealer says about the stock of a product. */
public enum StockStatus {

	IN_STOCK, LOW, OUT;

	/** {@link #OUT} is exactly 0 packages. */
	public boolean fits(int quantity) {
		return (this == OUT) == (quantity == 0);
	}

}
