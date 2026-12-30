package lk.agritech.connect.shared.limit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The limits on requests ({@code agritech.limits.*} in application.properties).
 * <p>
 * "Per place" means per internet address. Many phones can share one address (a mobile
 * network, a village office), so these limits are far above what one person needs. They
 * stop a program that tries thousands of times, not a group of people.
 *
 * @param user every request of one signed-in user
 * @param signIn sign-in attempts from one place, for all accounts together
 * @param register new accounts from one place
 * @param passwordReset asking for a reset link or using one, from one place
 * @param refresh new access tokens for one place
 * @param open the other requests without an access token, from one place
 */
@ConfigurationProperties("agritech.limits")
public record LimitProperties(Limit user, Limit signIn, Limit register, Limit passwordReset, Limit refresh,
		Limit open) {

}
