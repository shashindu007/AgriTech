package lk.agritech.connect.accounts.internal.service;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * How long a signed-in session lasts ({@code agritech.accounts.session.*} in
 * application.properties).
 *
 * @param idleTimeout a session that is not used for this long expires
 * @param maxLifetime a session never lasts longer than this, however often it is used
 */
@ConfigurationProperties("agritech.accounts.session")
public record SessionProperties(@DefaultValue("14d") Duration idleTimeout, @DefaultValue("90d") Duration maxLifetime) {

}
