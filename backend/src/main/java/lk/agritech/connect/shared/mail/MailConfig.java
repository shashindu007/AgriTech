package lk.agritech.connect.shared.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Sends through the email server when one is set; otherwise no email leaves the app. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MailProperties.class)
class MailConfig {

	private static final Logger log = LoggerFactory.getLogger(MailConfig.class);

	@Bean
	EmailSender emailSender(MailProperties properties) {
		if (properties.configured()) {
			log.info("Emails are sent through {}:{}", properties.host(), properties.port());
			return new SmtpEmailSender(properties);
		}
		log.warn("No email server is set (MAIL_HOST), so no email is sent. Fine on a laptop, not on a server.");
		return (email) -> log.warn("Email \"{}\" not sent: no email server is set", email.subject());
	}

}
