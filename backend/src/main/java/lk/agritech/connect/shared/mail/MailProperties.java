package lk.agritech.connect.shared.mail;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * Settings for emails ({@code agritech.mail.*} in application.properties).
 *
 * @param host the email server; empty on a laptop without Mailpit and in tests, which
 * turns sending off
 * @param port 587 for STARTTLS, 1025 for Mailpit
 * @param username empty when the server needs no sign-in, as Mailpit
 * @param password from the password manager, never in Git
 * @param startTls whether the connection must be encrypted; false only for Mailpit
 * @param from the sender address that people see
 * @param websiteUrl the address of the website, for the links in emails
 */
@ConfigurationProperties("agritech.mail")
public record MailProperties(@DefaultValue("") String host, @DefaultValue("587") int port,
		@DefaultValue("") String username, @DefaultValue("") String password, @DefaultValue("true") boolean startTls,
		@DefaultValue("no-reply@agritech.lk") String from, @DefaultValue("http://localhost:5173") URI websiteUrl) {

	boolean configured() {
		return StringUtils.hasText(this.host);
	}

	/** A link to a page of the website, such as {@code /reset-password}. */
	public String link(String path) {
		String base = this.websiteUrl.toString();
		return (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + path;
	}

	/** Never prints the password. */
	@Override
	public String toString() {
		return "MailProperties[host=" + this.host + ", port=" + this.port + ", from=" + this.from + "]";
	}

}
