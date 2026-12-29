package lk.agritech.connect.notifications.internal.domain;

import java.util.EnumSet;
import java.util.Set;

import lk.agritech.connect.notifications.NotificationType;

/** Which notifications a user may switch off (ATC-086). */
public final class PreferenceRules {

	/**
	 * News about the user's own account, such as a warning of an administrator. Nobody
	 * may miss it. Every other type can be switched off, also one that is added later.
	 */
	private static final Set<NotificationType> ALWAYS_ON = EnumSet.of(NotificationType.VERIFICATION_RESULT,
			NotificationType.MODERATION);

	private PreferenceRules() {
	}

	public static boolean canSwitchOff(NotificationType type) {
		return !ALWAYS_ON.contains(type);
	}

}
