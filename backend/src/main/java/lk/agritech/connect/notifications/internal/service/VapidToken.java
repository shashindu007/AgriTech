package lk.agritech.connect.notifications.internal.service;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/** Proves to a push service that a message is from us (VAPID, RFC 8292, ATC-088). */
final class VapidToken {

	/** A push service refuses more than 24 hours. */
	private static final Duration VALID = Duration.ofHours(12);

	private VapidToken() {
	}

	/**
	 * @param endpoint the browser's address at its push service
	 * @param contact an email address for the push service, when we send something wrong
	 * @return the value of the header {@code Authorization}
	 */
	static String header(URI endpoint, PushProperties keys, String contact, Instant now) throws JOSEException {
		SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.ES256),
				new JWTClaimsSet.Builder().audience(endpoint.getScheme() + "://" + endpoint.getHost())
					.expirationTime(Date.from(now.plus(VALID)))
					.subject("mailto:" + contact)
					.build());
		token.sign(new ECDSASigner(keys.pair()));
		return "vapid t=" + token.serialize() + ", k=" + keys.publicKey();
	}

}
