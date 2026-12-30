package lk.agritech.connect.notifications.internal.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;

import com.nimbusds.jose.JOSEException;
import lk.agritech.connect.notifications.internal.domain.DeliveryRules;
import lk.agritech.connect.notifications.internal.domain.PushRules;
import lk.agritech.connect.notifications.internal.repository.PushSubscriptionQueries.Browser;
import lk.agritech.connect.shared.mail.MailProperties;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Hands an encrypted message to the push service of a browser (RFC 8030, ATC-088). It
 * never follows a redirect: only the addresses in {@link PushRules} may be called.
 */
@Component
class PushClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);

	private static final Duration READ_TIMEOUT = Duration.ofSeconds(8);

	private final RestClient http;

	private final PushProperties keys;

	private final MailProperties mail;

	@Autowired
	PushClient(PushProperties keys, MailProperties mail) {
		this(RestClient.builder().requestFactory(requestFactory()), keys, mail);
	}

	PushClient(RestClient.Builder http, PushProperties keys, MailProperties mail) {
		this.http = http.build();
		this.keys = keys;
		this.mail = mail;
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
			.connectTimeout(CONNECT_TIMEOUT)
			.followRedirects(HttpClient.Redirect.NEVER)
			.build());
		factory.setReadTimeout(READ_TIMEOUT);
		return factory;
	}

	Answer send(byte[] text, Browser browser, Instant now) {
		// Checked when it was saved, and again here, where a mistake would do harm
		if (!PushRules.isPushService(browser.endpoint())) {
			return Answer.GONE;
		}
		URI endpoint = URI.create(browser.endpoint());
		try {
			HttpStatusCode status = this.http.post()
				.uri(endpoint)
				.header(HttpHeaders.AUTHORIZATION, VapidToken.header(endpoint, this.keys, this.mail.from(), now))
				.header(HttpHeaders.CONTENT_ENCODING, "aes128gcm")
				.header("TTL", String.valueOf(DeliveryRules.MOST_AGE.toSeconds()))
				.contentType(MediaType.APPLICATION_OCTET_STREAM)
				.body(PushMessageEncryptor.encrypt(text, browser))
				.exchange((request, response) -> response.getStatusCode());
			return answer(status);
		}
		catch (RestClientException ex) {
			return Answer.failed(NestedExceptionUtils.getMostSpecificCause(ex));
		}
		catch (GeneralSecurityException | JOSEException ex) {
			return Answer.failed(ex);
		}
	}

	private static Answer answer(HttpStatusCode status) {
		if (status.is2xxSuccessful()) {
			return Answer.TAKEN;
		}
		boolean gone = HttpStatus.GONE.isSameCodeAs(status) || HttpStatus.NOT_FOUND.isSameCodeAs(status);
		return gone ? Answer.GONE : new Answer(false, "Http" + status.value());
	}

	/**
	 * What the push service said.
	 *
	 * @param gone it does not know this browser any more, for example because the user
	 * took the permission back
	 * @param problem the kind of problem, or null. Never a message of a library: it can
	 * hold the address of the browser
	 */
	record Answer(boolean gone, String problem) {

		static final Answer TAKEN = new Answer(false, null);

		static final Answer GONE = new Answer(true, null);

		static Answer failed(Throwable cause) {
			return new Answer(false, cause.getClass().getSimpleName());
		}

	}

}
