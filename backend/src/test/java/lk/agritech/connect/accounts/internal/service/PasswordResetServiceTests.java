package lk.agritech.connect.accounts.internal.service;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import lk.agritech.connect.accounts.internal.repository.SessionQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.accounts.internal.repository.VerificationCodeQueries;
import lk.agritech.connect.shared.error.ApiException;
import lk.agritech.connect.shared.error.InvalidInputException;
import lk.agritech.connect.shared.mail.Email;
import lk.agritech.connect.shared.mail.EmailSender;
import lk.agritech.connect.shared.mail.MailProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** The reset email and the rules that need no database (ATC-003). Made-up people only. */
class PasswordResetServiceTests {

	private static final Instant NOW = Instant.parse("2026-12-26T04:30:00Z");

	private static final String EMAIL = "test.reset@example.com";

	private final UserQueries users = mock();

	private final VerificationCodeQueries codes = mock();

	private final PasswordEncoder encoder = mock();

	private final EmailSender emails = mock();

	private final MailProperties mail = new MailProperties("", 587, "", "", true, "no-reply@example.com",
			URI.create("https://agritech.example/"));

	private final PasswordResetService service = new PasswordResetService(this.users, this.codes,
			mock(SessionQueries.class), this.encoder, this.emails, this.mail,
			new TransactionTemplate(mock(PlatformTransactionManager.class)), Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void theEmailHasALinkWhoseHashIsSavedAndThatEndsIn30Minutes() {
		given(this.users.findByEmail(EMAIL)).willReturn(Optional.of(user("EN", true)));

		this.service.sendLink(" Test.Reset@Example.com ");

		Email email = sentEmail();
		assertThat(email.to()).isEqualTo(EMAIL);
		assertThat(email.subject()).isEqualTo("Choose a new AgriTech Connect password");
		assertThat(email.text()).startsWith("Hello Test Farmer,").contains("within 30 minutes");
		String link = email.text().lines().filter((line) -> line.startsWith("https://")).findFirst().orElseThrow();
		assertThat(link).startsWith("https://agritech.example/reset-password#token=");
		String code = link.substring(link.indexOf('=') + 1);
		assertThat(code).hasSize(43).matches("[A-Za-z0-9_-]+");
		verify(this.codes).insert(7L, VerificationCodeQueries.PASSWORD_RESET, RefreshToken.hash(code), NOW,
				NOW.plus(PasswordResetService.LINK_LIFETIME));
	}

	@Test
	void theEmailIsInSinhalaForASinhalaUserAndInEnglishForTamilForNow() {
		given(this.users.findByEmail(EMAIL)).willReturn(Optional.of(user("SI", true)));
		this.service.sendLink(EMAIL);
		assertThat(sentEmail().text()).startsWith("ආයුබෝවන් Test Farmer,").contains("මිනිත්තු 30");

		Email tamil = sendTo(user("TA", true));
		assertThat(tamil.text()).startsWith("Hello Test Farmer,");
	}

	@Test
	void noAccountOrABlockedOneGetsNoEmail() {
		given(this.users.findByEmail(anyString())).willReturn(Optional.empty());
		this.service.sendLink("nobody@example.com");

		given(this.users.findByEmail(EMAIL)).willReturn(Optional.of(user("EN", false)));
		this.service.sendLink(EMAIL);

		verify(this.codes, never()).insert(anyLong(), anyString(), anyString(), any(), any());
		verifyNoInteractions(this.emails);
	}

	@Test
	void theFourthLinkOfAnHourIsNotSent() {
		given(this.users.findByEmail(EMAIL)).willReturn(Optional.of(user("EN", true)));
		given(this.codes.countSince(eq(7L), eq(VerificationCodeQueries.PASSWORD_RESET), any()))
			.willReturn(PasswordResetService.LINKS_PER_HOUR);

		this.service.sendLink(EMAIL);

		verify(this.codes).countSince(7L, VerificationCodeQueries.PASSWORD_RESET, NOW.minusSeconds(3600));
		verify(this.codes, never()).insert(anyLong(), anyString(), anyString(), any(), any());
		verifyNoInteractions(this.emails);
	}

	@Test
	void aPasswordOfMoreThan72BytesIsRefusedBeforeAnythingElse() {
		// 32 characters, which the request allows, but 88 bytes
		String longPassword = "ගොවිතැන1".repeat(4);

		assertThatExceptionOfType(InvalidInputException.class)
			.isThrownBy(() -> this.service.choosePassword("code", longPassword));

		verifyNoInteractions(this.codes, this.encoder);
	}

	@Test
	void anUnknownLinkIsRefusedBeforeTheSlowPasswordHash() {
		given(this.codes.find(anyString(), anyString())).willReturn(Optional.empty());

		assertThatExceptionOfType(ApiException.class)
			.isThrownBy(() -> this.service.choosePassword("made-up", "chilli2027garden"))
			.withMessage(PasswordResetService.LINK_NOT_VALID);

		verifyNoInteractions(this.encoder);
	}

	private Email sendTo(UserRow user) {
		UserQueries otherUsers = mock();
		EmailSender otherEmails = mock();
		given(otherUsers.findByEmail(EMAIL)).willReturn(Optional.of(user));
		new PasswordResetService(otherUsers, this.codes, mock(SessionQueries.class), this.encoder, otherEmails,
				this.mail, new TransactionTemplate(mock(PlatformTransactionManager.class)),
				Clock.fixed(NOW, ZoneOffset.UTC))
			.sendLink(EMAIL);
		ArgumentCaptor<Email> email = ArgumentCaptor.forClass(Email.class);
		verify(otherEmails).send(email.capture());
		return email.getValue();
	}

	private Email sentEmail() {
		ArgumentCaptor<Email> email = ArgumentCaptor.forClass(Email.class);
		verify(this.emails).send(email.capture());
		return email.getValue();
	}

	private static UserRow user(String language, boolean active) {
		return new UserRow(7L, "Test Farmer", EMAIL, language, active, "hash");
	}

}
