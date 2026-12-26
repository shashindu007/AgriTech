package lk.agritech.connect.shared.mail;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** Which sender the app gets, and the settings that must not leak (ATC-003). */
@ExtendWith(OutputCaptureExtension.class)
class MailConfigTests {

	private final ApplicationContextRunner context = new ApplicationContextRunner()
		.withUserConfiguration(MailConfig.class);

	@Test
	void withAnEmailServerEmailsGoThroughSmtp(CapturedOutput output) {
		this.context.withPropertyValues("agritech.mail.host=smtp.example.com", "agritech.mail.port=2525").run((app) -> {
			assertThat(app).hasSingleBean(EmailSender.class);
			assertThat(app.getBean(EmailSender.class)).isInstanceOf(SmtpEmailSender.class);
		});

		assertThat(output).contains("Emails are sent through smtp.example.com:2525");
	}

	@Test
	void withoutAnEmailServerNoEmailLeavesTheApp(CapturedOutput output) {
		this.context.run((app) -> {
			EmailSender sender = app.getBean(EmailSender.class);
			assertThat(sender).isNotInstanceOf(SmtpEmailSender.class);

			sender.send(new Email("test.person@example.com", "Reset your password", "secret link"));
		});

		assertThat(output).contains("No email server is set (MAIL_HOST)")
			.contains("Email \"Reset your password\" not sent: no email server is set")
			.doesNotContain("test.person@example.com");
	}

	@Test
	void linksHaveOneSlashWhetherTheWebsiteAddressEndsInOneOrNot() {
		assertThat(properties("https://agritech.example").link("/reset-password"))
			.isEqualTo("https://agritech.example/reset-password");
		assertThat(properties("https://agritech.example/").link("/reset-password"))
			.isEqualTo("https://agritech.example/reset-password");
	}

	@Test
	void neverPrintsThePasswordTheAddressOrTheText() {
		assertThat(properties("https://agritech.example"))
			.hasToString("MailProperties[host=smtp.example.com, port=587, from=no-reply@example.com]");
		assertThat(new Email("test.person@example.com", "Reset your password", "secret link"))
			.hasToString("Email[subject=Reset your password]");
	}

	private static MailProperties properties(String websiteUrl) {
		return new MailProperties("smtp.example.com", 587, "mailer", "test-only", true, "no-reply@example.com",
				URI.create(websiteUrl));
	}

}
