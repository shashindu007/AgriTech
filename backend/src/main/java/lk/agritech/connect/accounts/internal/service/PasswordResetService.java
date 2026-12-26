package lk.agritech.connect.accounts.internal.service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import lk.agritech.connect.accounts.internal.domain.EmailAddress;
import lk.agritech.connect.accounts.internal.repository.SessionQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.repository.VerificationCodeQueries;
import lk.agritech.connect.accounts.internal.repository.VerificationCodeQueries.CodeRow;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.ErrorCode;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.mail.Email;
import lk.agritech.connect.shared.mail.EmailSender;
import lk.agritech.connect.shared.mail.MailProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Choosing a new password with a link sent by email (ATC-003).
 * <ul>
 * <li>Asking for a link gives the same answer for every email address, so nobody can find
 * out who has an account. Only an active account gets an email.</li>
 * <li>A link holds 256 random bits and works once, for 30 minutes. The database keeps
 * only its hash.</li>
 * <li>An account gets at most 3 links an hour, so nobody can fill a mailbox.</li>
 * <li>A new password ends every session and every other link of the account.</li>
 * </ul>
 */
@Service
public class PasswordResetService {

	static final Duration LINK_LIFETIME = Duration.ofMinutes(30);

	static final int LINKS_PER_HOUR = 3;

	/** Codes are deleted when they cannot be used or counted any more. */
	static final Duration KEEP_CODES = Duration.ofDays(1);

	static final String LINK_NOT_VALID = "This link no longer works. Ask for a new one.";

	static final String PASSWORD_TOO_LONG = "This password is too long. Use a shorter one.";

	private static final int CODE_BYTES = 32;

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

	private final UserQueries users;

	private final VerificationCodeQueries codes;

	private final SessionQueries sessions;

	private final PasswordEncoder passwordEncoder;

	private final EmailSender emails;

	private final MailProperties mail;

	private final TransactionTemplate transaction;

	private final Clock clock;

	@Autowired
	PasswordResetService(UserQueries users, VerificationCodeQueries codes, SessionQueries sessions,
			PasswordEncoder passwordEncoder, EmailSender emails, MailProperties mail,
			PlatformTransactionManager transactionManager) {
		this(users, codes, sessions, passwordEncoder, emails, mail, new TransactionTemplate(transactionManager),
				Clock.systemUTC());
	}

	PasswordResetService(UserQueries users, VerificationCodeQueries codes, SessionQueries sessions,
			PasswordEncoder passwordEncoder, EmailSender emails, MailProperties mail, TransactionTemplate transaction,
			Clock clock) {
		this.users = users;
		this.codes = codes;
		this.sessions = sessions;
		this.passwordEncoder = passwordEncoder;
		this.emails = emails;
		this.mail = mail;
		this.transaction = transaction;
		this.clock = clock;
	}

	/**
	 * Sends a link when an active account has this email. The email goes out after the
	 * code is saved, in the background.
	 */
	public void sendLink(String email) {
		Optional<Email> message = this.transaction.execute((status) -> saveCode(EmailAddress.normalize(email)));
		message.ifPresent(this.emails::send);
	}

	/**
	 * Saves the new password when the code is right, and ends every session.
	 * @throws ApiException 400 BAD_REQUEST when the link is unknown, used or too old
	 * @throws InvalidInputException when the password has more than 72 bytes
	 */
	public void choosePassword(String token, String newPassword) {
		if (newPassword.getBytes(StandardCharsets.UTF_8).length > RegistrationService.MAX_PASSWORD_BYTES) {
			throw new InvalidInputException(List.of(new InvalidField("newPassword", PASSWORD_TOO_LONG)));
		}
		String hash = RefreshToken.hash(token);
		// Unknown links are refused before the slow password hash
		if (this.codes.find(hash, VerificationCodeQueries.PASSWORD_RESET).isEmpty()) {
			throw linkNotValid();
		}
		String passwordHash = this.passwordEncoder.encode(newPassword);
		this.transaction.executeWithoutResult((status) -> savePassword(hash, passwordHash));
	}

	private Optional<Email> saveCode(String email) {
		UserRow user = this.users.findByEmail(email).filter(UserRow::active).orElse(null);
		if (user == null) {
			return Optional.empty();
		}
		Instant now = this.clock.instant();
		// One request at a time per user, so the count of the last hour is right
		this.users.lock(user.id());
		this.codes.deleteOlderThan(user.id(), VerificationCodeQueries.PASSWORD_RESET, now.minus(KEEP_CODES));
		if (this.codes.countSince(user.id(), VerificationCodeQueries.PASSWORD_RESET,
				now.minus(Duration.ofHours(1))) >= LINKS_PER_HOUR) {
			log.info("No new password reset link for user {}: {} in the last hour", user.id(), LINKS_PER_HOUR);
			return Optional.empty();
		}
		String code = newCode();
		this.codes.insert(user.id(), VerificationCodeQueries.PASSWORD_RESET, RefreshToken.hash(code), now,
				now.plus(LINK_LIFETIME));
		return Optional.of(ResetEmail.of(user, this.mail.link("/reset-password#token=" + code)));
	}

	/**
	 * The user is locked before the code, in the same order as {@link #saveCode}, so the
	 * two never wait for each other.
	 */
	private void savePassword(String hash, String passwordHash) {
		Instant now = this.clock.instant();
		CodeRow found = this.codes.find(hash, VerificationCodeQueries.PASSWORD_RESET).orElseThrow(this::linkNotValid);
		this.users.lock(found.userId());
		CodeRow code = this.codes.findLocked(hash, VerificationCodeQueries.PASSWORD_RESET)
			.filter((row) -> row.usableAt(now))
			.orElseThrow(this::linkNotValid);
		UserRow user = this.users.findById(code.userId()).filter(UserRow::active).orElseThrow(this::linkNotValid);
		this.users.setPasswordHash(user.id(), passwordHash);
		this.codes.useAll(user.id(), VerificationCodeQueries.PASSWORD_RESET, now);
		this.sessions.endAll(user.id(), now);
		log.info("User {} chose a new password; all sessions are ended", user.id());
	}

	private ApiException linkNotValid() {
		return new ApiException(ErrorCode.BAD_REQUEST, LINK_NOT_VALID);
	}

	private static String newCode() {
		byte[] bytes = new byte[CODE_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

}
