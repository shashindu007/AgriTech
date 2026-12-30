package lk.agritech.connect.notifications.internal.service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.internal.domain.PreferenceRules;
import lk.agritech.connect.notifications.internal.repository.PreferenceQueries;
import lk.agritech.connect.notifications.internal.repository.PreferenceQueries.SavedChoice;
import lk.agritech.connect.notifications.internal.web.dto.PreferencesResponse;
import lk.agritech.connect.notifications.internal.web.dto.PreferencesResponse.PreferenceResponse;
import lk.agritech.connect.notifications.internal.web.dto.SavePreferencesRequest;
import lk.agritech.connect.notifications.internal.web.dto.SavePreferencesRequest.Choice;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which notifications a user wants (ATC-086). Everything is on in the app until the user
 * switches it off, and off for email until the user switches it on (ATC-087). Push is on
 * for every type once the user turns on a browser (ATC-088).
 * {@link NotificationService#send} asks here, so no other module has to know about it.
 */
@Service
public class PreferenceService {

	private final PreferenceQueries preferences;

	PreferenceService(PreferenceQueries preferences) {
		this.preferences = preferences;
	}

	/** Every type, with the choice of this user. */
	@Transactional(readOnly = true)
	public PreferencesResponse get(long userId) {
		Map<NotificationType, SavedChoice> saved = this.preferences.findAll(userId);
		return new PreferencesResponse(Arrays.stream(NotificationType.values()).map((type) -> {
			SavedChoice choice = inEffect(type, saved.getOrDefault(type, SavedChoice.NONE));
			return new PreferenceResponse(type, choice.inApp(), PreferenceRules.canSwitchOff(type), choice.email(),
					choice.push());
		}).toList());
	}

	/**
	 * Saves the choices in the request. The other types stay as they are.
	 * @throws InvalidInputException when a type that is always on is switched off; then
	 * nothing is saved (400)
	 */
	@Transactional
	public PreferencesResponse save(long userId, SavePreferencesRequest request) {
		List<InvalidField> refused = request.choices()
			.stream()
			.filter((choice) -> !choice.inApp() && !PreferenceRules.canSwitchOff(choice.type()))
			.map((choice) -> new InvalidField(choice.type().name(),
					"This news is about your account. It is always on."))
			.toList();
		if (!refused.isEmpty()) {
			throw new InvalidInputException(refused);
		}
		for (Choice choice : request.choices()) {
			this.preferences.save(userId, choice.type(), choice.inApp(), choice.email(), choice.push());
		}
		return get(userId);
	}

	/** How this user wants to be told about this type. */
	SavedChoice choice(long userId, NotificationType type) {
		return inEffect(type, this.preferences.find(userId, type).orElse(SavedChoice.NONE));
	}

	/**
	 * An email or a push message is a copy of what is in the app, so there is none for a
	 * type that is off there.
	 */
	private static SavedChoice inEffect(NotificationType type, SavedChoice saved) {
		boolean inApp = saved.inApp() || !PreferenceRules.canSwitchOff(type);
		return new SavedChoice(inApp, inApp && saved.email(), inApp && saved.push());
	}

	/** Switches off every email of this user; the app stays as it is. */
	void stopEmails(long userId) {
		this.preferences.stopEmails(userId);
	}

}
