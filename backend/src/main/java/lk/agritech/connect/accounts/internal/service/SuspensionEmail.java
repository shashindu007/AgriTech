package lk.agritech.connect.accounts.internal.service;

import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.shared.mail.Email;

/**
 * The emails about a suspended account (ATC-092), in the user's language. The user cannot
 * sign in, so a notification on the website would never be read. Tamil gets the English
 * text until a Tamil translation is checked.
 */
final class SuspensionEmail {

	private static final String SUSPENDED_SUBJECT_EN = "Your AgriTech Connect account is suspended";

	private static final String SUSPENDED_EN = """
			Hello %s,

			An administrator suspended your AgriTech Connect account. You cannot sign in or trade \
			for now. Your listings are paused and your open offers are closed.

			Reason: %s

			AgriTech Connect
			""";

	private static final String SUSPENDED_SUBJECT_SI = "ඔබගේ AgriTech Connect ගිණුම අත්හිටුවා ඇත";

	private static final String SUSPENDED_SI = """
			ආයුබෝවන් %s,

			පරිපාලකයෙක් ඔබගේ AgriTech Connect ගිණුම අත්හිටුවා ඇත. දැනට ඔබට පිවිසීමට හෝ \
			ගනුදෙනු කිරීමට නොහැක. ඔබගේ ලැයිස්තුගත කිරීම් තාවකාලිකව නවතා ඇති අතර විවෘත මිල යෝජනා වසා ඇත.

			හේතුව: %s

			AgriTech Connect
			""";

	private static final String LIFTED_SUBJECT_EN = "You can use AgriTech Connect again";

	private static final String LIFTED_EN = """
			Hello %s,

			Your AgriTech Connect account is open again. You can sign in with your old password. \
			Your listings are still paused: publish them again when you are ready.

			AgriTech Connect
			""";

	private static final String LIFTED_SUBJECT_SI = "ඔබට නැවත AgriTech Connect භාවිතා කළ හැක";

	private static final String LIFTED_SI = """
			ආයුබෝවන් %s,

			ඔබගේ AgriTech Connect ගිණුම නැවත විවෘත කර ඇත. ඔබගේ පැරණි මුරපදයෙන් පිවිසිය හැක. \
			ඔබගේ ලැයිස්තුගත කිරීම් තවමත් තාවකාලිකව නවතා ඇත: ඔබ සූදානම් වූ විට ඒවා නැවත පළ කරන්න.

			AgriTech Connect
			""";

	private SuspensionEmail() {
	}

	static Email suspended(UserRow user, String reason) {
		return isSinhala(user)
				? new Email(user.email(), SUSPENDED_SUBJECT_SI, SUSPENDED_SI.formatted(user.fullName(), reason))
				: new Email(user.email(), SUSPENDED_SUBJECT_EN, SUSPENDED_EN.formatted(user.fullName(), reason));
	}

	static Email lifted(UserRow user) {
		return isSinhala(user) ? new Email(user.email(), LIFTED_SUBJECT_SI, LIFTED_SI.formatted(user.fullName()))
				: new Email(user.email(), LIFTED_SUBJECT_EN, LIFTED_EN.formatted(user.fullName()));
	}

	private static boolean isSinhala(UserRow user) {
		return "SI".equals(user.preferredLanguage());
	}

}
