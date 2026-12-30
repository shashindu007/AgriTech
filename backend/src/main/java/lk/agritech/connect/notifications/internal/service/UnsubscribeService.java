package lk.agritech.connect.notifications.internal.service;

import java.security.SecureRandom;
import java.util.Base64;

import lk.agritech.connect.notifications.internal.repository.UnsubscribeCodeQueries;
import lk.agritech.connect.shared.error.NotFoundException;
import lk.agritech.connect.shared.mail.MailProperties;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stops the emails of a user with the link in any of them, without signing in (ATC-087).
 * The link holds 256 random bits. It can only switch emails off and never says whose it
 * is.
 */
@Service
public class UnsubscribeService {

	private static final int CODE_BYTES = 32;

	private static final SecureRandom RANDOM = new SecureRandom();

	private final UnsubscribeCodeQueries codes;

	private final PreferenceService preferences;

	private final MailProperties mail;

	UnsubscribeService(UnsubscribeCodeQueries codes, PreferenceService preferences, MailProperties mail) {
		this.codes = codes;
		this.preferences = preferences;
		this.mail = mail;
	}

	/**
	 * Doing it twice is fine.
	 * @throws NotFoundException when no email had this code (404)
	 */
	@Transactional
	public void stopEmails(String code) {
		long userId = this.codes.findUser(code).orElseThrow(() -> new NotFoundException("Unsubscribe link"));
		this.preferences.stopEmails(userId);
	}

	@Transactional
	StopLinks linksFor(long userId) {
		byte[] random = new byte[CODE_BYTES];
		RANDOM.nextBytes(random);
		String code = this.codes.codeOf(userId, Base64.getUrlEncoder().withoutPadding().encodeToString(random));
		// After the # a browser keeps the code to itself, so it is in no log
		return new StopLinks(this.mail.link("/unsubscribe#code=" + code),
				this.mail.link("/api/notifications/unsubscribe?code=" + code));
	}

	/**
	 * @param page for people: a page with one button
	 * @param request for mail programs: a POST to this address is enough
	 */
	record StopLinks(String page, String request) {

		/** Never prints the code, for example in a log line. */
		@Override
		public String toString() {
			return "StopLinks[****]";
		}

	}

}
