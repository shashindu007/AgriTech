package lk.agritech.connect.accounts.internal.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import lk.agritech.connect.accounts.internal.domain.EmailAddress;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFarmerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFormOptionsResponse;
import lk.agritech.connect.accounts.internal.web.dto.RegisteredUserResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A farmer creates an account (ATC-001).
 * <p>
 * The account, its FARMER role and the farmer profile are saved in one transaction, so
 * there is never a user without a role. The password is kept only as a BCrypt hash. The
 * caller signs in afterwards (ATC-002); registration gives no token.
 */
@Service
public class RegistrationService {

	/** BCrypt uses only the first 72 bytes of a password, so longer ones are refused. */
	static final int MAX_PASSWORD_BYTES = 72;

	/** Default language, matching the ER diagram codes (SI, TA, EN). */
	static final String DEFAULT_LANGUAGE = "SI";

	static final String EMAIL_TAKEN = "An account with this email address already exists. Sign in instead.";

	private final UserQueries users;

	private final PasswordEncoder passwordEncoder;

	RegistrationService(UserQueries users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * Checks and saves a new farmer account.
	 * @return the new account, without the password
	 * @throws InvalidInputException when a field breaks a rule that only the server can
	 * check (400)
	 * @throws ConflictException when the email address is already used (409)
	 */
	@Transactional
	public RegisteredUserResponse registerFarmer(RegisterFarmerRequest request) {
		String fullName = request.fullName();
		String email = EmailAddress.normalize(request.email());
		// The language is saved in upper case (ER diagram: SI, TA, EN), whatever case was
		// sent
		String language = (request.preferredLanguage() != null)
				? request.preferredLanguage().toUpperCase(java.util.Locale.ROOT) : DEFAULT_LANGUAGE;

		List<InvalidField> problems = new ArrayList<>();
		if (request.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			problems.add(new InvalidField("password", "This password is too long. Use a shorter one."));
		}
		if (!this.users.districtExists(request.districtId())) {
			problems.add(new InvalidField("districtId", "Choose a district from the list."));
		}
		if (!problems.isEmpty()) {
			throw new InvalidInputException(problems);
		}
		if (this.users.emailTaken(email)) {
			throw new ConflictException(EMAIL_TAKEN);
		}

		// The same email registered a moment ago: the unique index stops a second account
		long userId = this.users.insertUser(fullName, email, this.passwordEncoder.encode(request.password()), language)
			.orElseThrow(() -> new ConflictException(EMAIL_TAKEN));
		this.users.addRole(userId, Role.FARMER);
		this.users.insertFarmerProfile(userId, request.districtId());
		return new RegisteredUserResponse(userId, fullName, email, language, List.of(Role.FARMER.name()));
	}

	/** The districts for the sign-up form. */
	@Transactional(readOnly = true)
	public RegisterFormOptionsResponse formOptions() {
		return new RegisterFormOptionsResponse(this.users.districts()
			.stream()
			.map((d) -> new RegisterFormOptionsResponse.District(d.id(), d.nameEn(), d.nameSi(), d.nameTa()))
			.toList());
	}

}
