package lk.agritech.connect.shared.mail;

import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.util.StringUtils;

/**
 * Sends through an SMTP server, one virtual thread per email. The mail client is not a
 * Spring bean, so a slow email server never makes the health check fail.
 */
class SmtpEmailSender implements EmailSender, DisposableBean {

	private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

	/** How long to wait for the server, so a thread never hangs. */
	private static final String TIMEOUT_MS = "10000";

	private final JavaMailSender mail;

	private final String from;

	private final ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor();

	SmtpEmailSender(MailProperties properties) {
		this(mailClient(properties), properties.from());
	}

	/** Tests pass in a mail client that never connects. */
	SmtpEmailSender(JavaMailSender mail, String from) {
		this.mail = mail;
		this.from = from;
	}

	/** The SMTP client for the settings, with timeouts so a thread never hangs. */
	static JavaMailSenderImpl mailClient(MailProperties properties) {
		JavaMailSenderImpl mail = new JavaMailSenderImpl();
		mail.setHost(properties.host());
		mail.setPort(properties.port());
		boolean signIn = StringUtils.hasText(properties.username());
		if (signIn) {
			mail.setUsername(properties.username());
			mail.setPassword(properties.password());
		}
		mail.setDefaultEncoding("UTF-8");
		Properties smtp = mail.getJavaMailProperties();
		smtp.setProperty("mail.smtp.auth", String.valueOf(signIn));
		smtp.setProperty("mail.smtp.starttls.enable", String.valueOf(properties.startTls()));
		smtp.setProperty("mail.smtp.starttls.required", String.valueOf(properties.startTls()));
		smtp.setProperty("mail.smtp.connectiontimeout", TIMEOUT_MS);
		smtp.setProperty("mail.smtp.timeout", TIMEOUT_MS);
		smtp.setProperty("mail.smtp.writetimeout", TIMEOUT_MS);
		return mail;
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

	@Override
	public void sendAndWait(Email email) {
		try {
			this.mail.send((MimeMessagePreparator) (message) -> {
				MimeMessageHelper content = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
				content.setFrom(this.from);
				content.setTo(email.to());
				content.setSubject(email.subject());
				content.setText(email.text());
				if (email.unsubscribeUrl() != null) {
					message.setHeader("List-Unsubscribe", "<" + email.unsubscribeUrl() + ">");
					message.setHeader("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
				}
			});
		}
		catch (MailException ex) {
			throw new EmailNotSentException(ex.getClass().getSimpleName());
		}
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
