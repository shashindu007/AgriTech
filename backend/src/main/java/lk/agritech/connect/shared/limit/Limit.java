package lk.agritech.connect.shared.limit;

import java.time.Duration;

/**
 * So many requests at once, and then as many again, spread over a time.
 *
 * @param requests for example 5
 * @param per for example 15 minutes: after 5 quick requests, one more every 3 minutes
 */
public record Limit(int requests, Duration per) {

	public Limit {
		if (requests < 1 || per == null || !per.isPositive()) {
			throw new IllegalArgumentException("A limit needs at least 1 request and a time above 0");
		}
	}

}
