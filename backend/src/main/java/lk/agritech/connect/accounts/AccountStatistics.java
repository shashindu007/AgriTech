package lk.agritech.connect.accounts;

import java.util.Map;

/**
 * How many accounts can be used now (ATC-096). Suspended and removed accounts do not
 * count.
 *
 * @param total every account once
 * @param byRole every role name, also with 0. An account with two roles is in both, so
 * together they can be more than the total.
 */
public record AccountStatistics(long total, Map<String, Long> byRole) {

}
