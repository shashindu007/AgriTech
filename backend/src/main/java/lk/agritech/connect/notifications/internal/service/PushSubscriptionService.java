package lk.agritech.connect.notifications.internal.service;

import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.notifications.internal.domain.PushRules;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries;
import lk.agritech.connect.notifications.internal.web.dto.PushKeyResponse;
import lk.agritech.connect.notifications.internal.web.dto.PushSubscriptionRequest;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The browsers that a user wants to get push messages on (ATC-088).
 * {@link PushDeliveryService} sends to them.
 */
@Service
@EnableConfigurationProperties(PushProperties.class)
public class PushSubscriptionService {

	private final PushSubscriptionQueries subscriptions;

	private final PushProperties keys;

	PushSubscriptionService(PushSubscriptionQueries subscriptions, PushProperties keys) {
		this.subscriptions = subscriptions;
		this.keys = keys;
	}

	/** What a browser needs to subscribe. */
	public PushKeyResponse key() {
		return new PushKeyResponse(this.keys.configured() ? this.keys.publicKey() : null);
	}

	/**
	 * Saves this browser for the user. Sending it again is fine.
	 * @throws ConflictException when this server has no keys for push (409)
	 * @throws InvalidInputException when it is not from a browser we know (400)
	 */
	@Transactional
	public void save(long userId, PushSubscriptionRequest request) {
		if (!this.keys.configured()) {
			throw new ConflictException("Push notifications are not available now.");
		}
		check(request);
		this.subscriptions.save(userId, request.endpoint(), request.keys().p256dh(), request.keys().auth());
		this.subscriptions.keepNewest(userId, PushRules.MOST_PER_USER);
	}

	/** Forgets a browser of this user. When it is not known, there is nothing to do. */
	@Transactional
	public void delete(long userId, String endpoint) {
		this.subscriptions.delete(userId, endpoint);
	}

	private static void check(PushSubscriptionRequest request) {
		List<InvalidField> invalid = new ArrayList<>();
		if (!PushRules.isPushService(request.endpoint())) {
			invalid.add(new InvalidField("endpoint", "This is not the push service of a browser we know."));
		}
		if (!PushRules.isPublicKey(request.keys().p256dh())) {
			invalid.add(new InvalidField("keys.p256dh", "This is not the key of a browser."));
		}
		if (!PushRules.isSecret(request.keys().auth())) {
			invalid.add(new InvalidField("keys.auth", "This is not the secret of a browser."));
		}
		if (!invalid.isEmpty()) {
			throw new InvalidInputException(invalid);
		}
	}

}
