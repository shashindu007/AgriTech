package lk.agritech.connect.shared.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Without an email server no email leaves the app: on a laptop and in tests. */
class NoEmailSender implements EmailSender {

	private static final Logger log = LoggerFactory.getLogger(NoEmailSender.class);

	@Override
	public void send(Email email) {
		log.warn("Email \"{}\" not sent: no email server is set", email.subject());
	}

	@Override
	public void sendAndWait(Email email) {
		throw new EmailNotSentException("NoEmailServer");
	}

}
