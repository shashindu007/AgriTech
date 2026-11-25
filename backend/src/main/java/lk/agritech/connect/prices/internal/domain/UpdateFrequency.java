package lk.agritech.connect.prices.internal.domain;

/**
 * How often a price source really publishes new prices. Screens show it so nobody
 * mistakes old data for live prices (ATC-050).
 */
public enum UpdateFrequency {

	DAILY,

	WEEKLY,

	MONTHLY

}
