package lk.agritech.connect.shared.mail;

import java.net.URI;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessagePreparator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * The SMTP client settings and sending in the background (ATC-003). No email server
 * needed.
 */
@ExtendWith(OutputCaptureExtension.class)
class SmtpEmailSenderTests {

	private static final Email EMAIL = new Email("test.person@example.com", "Reset your password",
			"Open https://agritech.example/reset-password#secret-code");

	private final JavaMailSender mail = mock();

	@Test
	void signsInAndEncryptsWithTheSettingsOfTheServer() {
		JavaMailSenderImpl client = SmtpEmailSender.mailClient(properties("mailer", true));

		assertThat(client.getHost()).isEqualTo("smtp.example.com");
		assertThat(client.getPort()).isEqualTo(587);
		assertThat(client.getUsername()).isEqualTo("mailer");
		assertThat(client.getPassword()).isEqualTo("test-only");
		assertThat(client.getDefaultEncoding()).isEqualTo("UTF-8");
		assertThat(client.getJavaMailProperties()).containsEntry("mail.smtp.auth", "true")
			.containsEntry("mail.smtp.starttls.enable", "true")
			.containsEntry("mail.smtp.starttls.required", "true")
			.containsEntry("mail.smtp.connectiontimeout", "10000")
			.containsEntry("mail.smtp.timeout", "10000")
			.containsEntry("mail.smtp.writetimeout", "10000");
	}

	@Test
	void withoutAUsernameItDoesNotSignIn() {
		JavaMailSenderImpl client = SmtpEmailSender.mailClient(properties("", false));

		assertThat(client.getUsername()).isNull();
		assertThat(client.getPassword()).isNull();
		assertThat(client.getJavaMailProperties()).containsEntry("mail.smtp.auth", "false")
			.containsEntry("mail.smtp.starttls.enable", "false")
			.containsEntry("mail.smtp.starttls.required", "false");
	}

	@Test
	void sendsOnAnotherThreadFromTheSenderAddress() throws InterruptedException {
		AtomicBoolean onVirtualThread = new AtomicBoolean();
		willAnswer((invocation) -> {
			onVirtualThread.set(Thread.currentThread().isVirtual());
			return null;
		}).given(this.mail).send(any(SimpleMailMessage.class));
		SmtpEmailSender sender = new SmtpEmailSender(this.mail, "no-reply@example.com");

		sender.send(EMAIL);
		sender.destroy();

		ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(this.mail).send(sent.capture());
		assertThat(sent.getValue().getFrom()).isEqualTo("no-reply@example.com");
		assertThat(sent.getValue().getTo()).containsExactly("test.person@example.com");
		assertThat(sent.getValue().getSubject()).isEqualTo("Reset your password");
		assertThat(sent.getValue().getText()).isEqualTo(EMAIL.text());
		assertThat(onVirtualThread).isTrue();
	}

	@Test
	void aFailureIsLoggedWithoutTheAddressOrTheLink(CapturedOutput output) throws InterruptedException {
		willThrow(new MailSendException("550 no mailbox test.person@example.com")).given(this.mail)
			.send(any(SimpleMailMessage.class));
		SmtpEmailSender sender = new SmtpEmailSender(this.mail, "no-reply@example.com");

		sender.send(EMAIL);
		sender.destroy();

		assertThat(output).contains("An email \"Reset your password\" could not be sent: MailSendException")
			.doesNotContain("test.person@example.com")
			.doesNotContain("secret-code");
	}

	@Test
	void theJobWaitsAndTheReaderCanUnsubscribeInTheMailProgram() throws Exception {
		JavaMailSenderImpl real = new JavaMailSenderImpl();
		MimeMessage message = real.createMimeMessage();
		willAnswer((invocation) -> {
			invocation.<MimeMessagePreparator>getArgument(0).prepare(message);
			return null;
		}).given(this.mail).send(any(MimeMessagePreparator.class));

		new SmtpEmailSender(this.mail, "no-reply@example.com")
			.sendAndWait(new Email("test.person@example.com", "ඇණවුමක්", "පණිවිඩය", "https://agritech.example/stop"));

		assertThat(message.getSubject()).isEqualTo("ඇණවුමක්");
		assertThat(message.getContent()).isEqualTo("පණිවිඩය");
		assertThat(message.getAllRecipients()).extracting(Object::toString).containsExactly("test.person@example.com");
		assertThat(message.getFrom()).extracting(Object::toString).containsExactly("no-reply@example.com");
		assertThat(message.getHeader("List-Unsubscribe")).containsExactly("<https://agritech.example/stop>");
		assertThat(message.getHeader("List-Unsubscribe-Post")).containsExactly("List-Unsubscribe=One-Click");
	}

	@Test
	void theJobHearsOnlyTheKindOfProblem() {
		willThrow(new MailSendException("550 no mailbox test.person@example.com")).given(this.mail)
			.send(any(MimeMessagePreparator.class));

		assertThatExceptionOfType(EmailNotSentException.class)
			.isThrownBy(() -> new SmtpEmailSender(this.mail, "no-reply@example.com").sendAndWait(EMAIL))
			.withMessage("MailSendException")
			.withNoCause();
		assertThatExceptionOfType(EmailNotSentException.class).isThrownBy(() -> new NoEmailSender().sendAndWait(EMAIL));
	}

	private static MailProperties properties(String username, boolean startTls) {
		return new MailProperties("smtp.example.com", 587, username, "test-only", startTls, "no-reply@example.com",
				URI.create("https://agritech.example"));
	}

}
