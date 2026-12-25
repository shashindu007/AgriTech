package lk.agritech.connect.accounts.internal.service;

import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.shared.mail.Email;

/**
 * The email with the password reset link (ATC-003), in the user's language. Tamil gets
 * the English text until a Tamil translation is checked.
 */
final class ResetEmail {

	private static final String SUBJECT_EN = "Choose a new AgriTech Connect password";

	private static final String TEXT_EN = """
			Hello %s,

			Someone asked to change the password of your AgriTech Connect account. To choose a new \
			password, open this link within 30 minutes:

			%s

			The link works once. If you did not ask for it, ignore this email: your password stays \
			the same.

			AgriTech Connect
			""";

	private static final String SUBJECT_SI = "AgriTech Connect සඳහා නව මුරපදයක් තෝරන්න";

	private static final String TEXT_SI = """
			ආයුබෝවන් %s,

			ඔබගේ AgriTech Connect ගිණුමේ මුරපදය වෙනස් කිරීමට කෙනෙක් ඉල්ලා ඇත. නව මුරපදයක් \
			තෝරා ගැනීමට, මිනිත්තු 30ක් ඇතුළත මෙම සබැඳිය විවෘත කරන්න:

			%s

			මෙම සබැඳිය එක් වරක් පමණක් ක්‍රියා කරයි. ඔබ මෙය ඉල්ලුවේ නැත්නම්, මෙම විද්‍යුත් තැපැල් පණිවිඩය \
			නොසලකා හරින්න: ඔබගේ මුරපදය වෙනස් නොවේ.

			AgriTech Connect
			""";

	private ResetEmail() {
	}

	static Email of(UserRow user, String link) {
		if ("SI".equals(user.preferredLanguage())) {
			return new Email(user.email(), SUBJECT_SI, TEXT_SI.formatted(user.fullName(), link));
		}
		return new Email(user.email(), SUBJECT_EN, TEXT_EN.formatted(user.fullName(), link));
	}

}
