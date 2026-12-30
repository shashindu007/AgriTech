package lk.agritech.connect.notifications.internal.web.dto;

import java.util.List;

import lk.agritech.connect.notifications.NotificationType;

/** Which notifications the signed-in user wants (ATC-086), one item for each type. */
public record PreferencesResponse(List<PreferenceResponse> items) {

	/**
	 * @param inApp whether the user is told in the app
	 * @param canSwitchOff false for news about the user's own account, which is always on
	 * @param email whether the user also gets an email (ATC-087)
	 * @param push whether it also goes to the browsers that the user turned on (ATC-088)
	 */
	public record PreferenceResponse(NotificationType type, boolean inApp, boolean canSwitchOff, boolean email,
			boolean push) {

	}

}
