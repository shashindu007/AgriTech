package lk.agritech.connect.accounts.internal.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import lk.agritech.connect.accounts.internal.domain.EmailAddress;
import lk.agritech.connect.accounts.internal.domain.PhoneNumber;
import lk.agritech.connect.accounts.internal.domain.Role;
import lk.agritech.connect.accounts.internal.repository.BuyerQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.web.dto.BuyerDetails;
import lk.agritech.connect.accounts.internal.web.dto.NewAccount;
import lk.agritech.connect.accounts.internal.web.dto.RegisterBuyerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterDealerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFarmerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterOfficerRequest;
import lk.agritech.connect.accounts.internal.web.dto.RegisterFormOptionsResponse;
import lk.agritech.connect.accounts.internal.web.dto.RegisteredUserResponse;
import lk.agritech.connect.shared.error.ConflictException;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Someone creates an account: a farmer (ATC-001), a buyer (ATC-007), or a dealer or
 * officer, who has no role until an administrator approves the account (ATC-008).
 * <p>
 * The account, its role and the profile are saved in one transaction, so there is never
 * half an account. The password is kept only as a BCrypt hash. The caller signs in
 * afterwards (ATC-002); registration gives no token.
 */
@Service
public class RegistrationService {

	/** BCrypt uses only the first 72 bytes of a password, so longer ones are refused. */
	static final int MAX_PASSWORD_BYTES = 72;

	/** Default language, matching the ER diagram codes (SI, TA, EN). */
	static final String DEFAULT_LANGUAGE = "SI";

	static final String EMAIL_TAKEN = "An account with this email address already exists. Sign in instead.";

	static final String UNKNOWN_DISTRICT = "Choose a district from the list.";

	private final UserQueries users;

	private final BuyerQueries buyers;

	private final ApplicationService applications;

	private final PasswordEncoder passwordEncoder;

	RegistrationService(UserQueries users, BuyerQueries buyers, ApplicationService applications,
			PasswordEncoder passwordEncoder) {
		this.users = users;
		this.buyers = buyers;
		this.applications = applications;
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
		RegisteredUserResponse user = createAccount(request.account(), "", request.districtId(), "",
				List.of(Role.FARMER));
		this.users.insertFarmerProfile(user.id(), request.districtId());
		return user;
	}

	/**
	 * The same for a buyer or trader (ATC-007), who can use the market at once.
	 */
	@Transactional
	public RegisteredUserResponse registerBuyer(RegisterBuyerRequest request) {
		BuyerDetails details = request.profile();
		RegisteredUserResponse user = createAccount(request.account(), "account.", details.districtId(), "profile.",
				List.of(Role.BUYER));
		this.buyers.insert(user.id(), details.businessName(), details.districtId(),
				PhoneNumber.normalize(details.phone()));
		return user;
	}

	/** An agro-dealer signs up and waits for approval, without a role (ATC-008). */
	@Transactional
	public RegisteredUserResponse registerDealer(RegisterDealerRequest request) {
		RegisteredUserResponse user = createAccount(request.account(), "account.", request.profile().districtId(),
				"profile.", List.of());
		this.applications.openForDealer(user.id(), request.profile());
		return user;
	}

	/** An agricultural officer signs up and waits for approval (ATC-008). */
	@Transactional
	public RegisteredUserResponse registerOfficer(RegisterOfficerRequest request) {
		RegisteredUserResponse user = createAccount(request.account(), "account.", request.profile().districtId(),
				"profile.", List.of());
		this.applications.openForOfficer(user.id(), request.profile());
		return user;
	}

	/**
	 * Saves the user and the roles that need no approval.
	 * @param accountPath where the account fields are in the request, for the error
	 * messages
	 * @param profilePath the same for the district
	 */
	private RegisteredUserResponse createAccount(NewAccount account, String accountPath, int districtId,
			String profilePath, List<Role> roles) {
		String email = EmailAddress.normalize(account.email());
		// The language is saved in upper case (ER diagram: SI, TA, EN), whatever case was
		// sent
		String language = (account.preferredLanguage() != null) ? account.preferredLanguage().toUpperCase(Locale.ROOT)
				: DEFAULT_LANGUAGE;

		List<InvalidField> problems = new ArrayList<>();
		if (account.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			problems.add(new InvalidField(accountPath + "password", "This password is too long. Use a shorter one."));
		}
		if (!this.users.districtExists(districtId)) {
			problems.add(new InvalidField(profilePath + "districtId", UNKNOWN_DISTRICT));
		}
		if (!problems.isEmpty()) {
			throw new InvalidInputException(problems);
		}
		if (this.users.emailTaken(email)) {
			throw new ConflictException(EMAIL_TAKEN);
		}

		// The same email registered a moment ago: the unique index stops a second account
		long userId = this.users
			.insertUser(account.fullName(), email, this.passwordEncoder.encode(account.password()), language)
			.orElseThrow(() -> new ConflictException(EMAIL_TAKEN));
		roles.forEach((role) -> this.users.addRole(userId, role));
		return new RegisteredUserResponse(userId, account.fullName(), email, language,
				roles.stream().map(Role::name).toList());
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
