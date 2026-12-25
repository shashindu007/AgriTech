package lk.agritech.connect.shared.mail;

import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.util.StringUtils;

/**
 * Sends through an SMTP server, one virtual thread per email. The mail client is not a
 * Spring bean, so a slow email server never makes the health check fail.
 */
class SmtpEmailSender implements EmailSender, DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

	/** How long to wait for the server, so a thread never hangs. */
	private static final String TIMEOUT_MS = "10000";

	private final JavaMailSenderImpl mail = new JavaMailSenderImpl();

	private final String from;

	private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

	SmtpEmailSender(MailProperties properties) {
		this.mail.setHost(properties.host());
		this.mail.setPort(properties.port());
		if (StringUtils.hasText(properties.username())) {
			this.mail.setUsername(properties.username());
			this.mail.setPassword(properties.password());
		}
		this.mail.setDefaultEncoding("UTF-8");
		Properties smtp = this.mail.getJavaMailProperties();
		smtp.setProperty("mail.smtp.auth", String.valueOf(StringUtils.hasText(properties.username())));
		smtp.setProperty("mail.smtp.starttls.enable", String.valueOf(properties.startTls()));
		smtp.setProperty("mail.smtp.starttls.required", String.valueOf(properties.startTls()));
		smtp.setProperty("mail.smtp.connectiontimeout", TIMEOUT_MS);
		smtp.setProperty("mail.smtp.timeout", TIMEOUT_MS);
		smtp.setProperty("mail.smtp.writetimeout", TIMEOUT_MS);
		this.from = properties.from();
	}

	@Override
	public void send(Email email) {
		SimpleMailMessage message = new SimpleMailMessage();
		message.setFrom(this.from);
		message.setTo(email.to());
		message.setSubject(email.subject());
		message.setText(email.text());
		this.threads.execute(() -> {
			try {
				this.mail.send(message);
			}
			catch (MailException ex) {
				// No address or text in the log: the text can hold a secret link
				log.error("An email \"{}\" could not be sent: {}", email.subject(), ex.getClass().getSimpleName());
			}
		});
	}

	/** Lets the emails that are on their way finish when the app stops. */
	@Override
	public void destroy() throws InterruptedException {
		this.threads.shutdown();
		if (!this.threads.awaitTermination(15, TimeUnit.SECONDS)) {
			log.warn("Some emails were not sent before the app stopped");
		}
	}

}
