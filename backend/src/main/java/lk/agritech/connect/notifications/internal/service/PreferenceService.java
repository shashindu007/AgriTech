package lk.agritech.connect.notifications.internal.service;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import lk.agritech.connect.notifications.NotificationType;
import lk.agritech.connect.notifications.internal.domain.PreferenceRules;
import lk.agritech.connect.notifications.internal.repository.PreferenceQueries;
import lk.agritech.connect.notifications.internal.web.dto.PreferencesResponse;
import lk.agritech.connect.notifications.internal.web.dto.PreferencesResponse.PreferenceResponse;
import lk.agritech.connect.notifications.internal.web.dto.SavePreferencesRequest;
import lk.agritech.connect.notifications.internal.web.dto.SavePreferencesRequest.Choice;
import lk.agritech.connect.shared.error.InvalidField;
import lk.agritech.connect.shared.error.InvalidInputException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Which notifications a user wants (ATC-086). Everything is on until the user switches it
 * off. {@link NotificationService#send} asks here, so no other module has to know about
 * it.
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
		Set<NotificationType> switchedOff = this.preferences.findSwitchedOff(userId);
		return new PreferencesResponse(Arrays.stream(NotificationType.values()).map((type) -> {
			boolean canSwitchOff = PreferenceRules.canSwitchOff(type);
			return new PreferenceResponse(type, !canSwitchOff || !switchedOff.contains(type), canSwitchOff);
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
			this.preferences.save(userId, choice.type(), choice.inApp());
		}
		return get(userId);
	}

	/** Whether this user wants to be told about this type. */
	boolean wants(long userId, NotificationType type) {
		return !PreferenceRules.canSwitchOff(type) || !this.preferences.isSwitchedOff(userId, type);
	}

}
