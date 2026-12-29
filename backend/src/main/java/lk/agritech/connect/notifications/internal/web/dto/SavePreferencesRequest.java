package lk.agritech.connect.notifications.internal.web.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.notifications.NotificationType;

/**
 * The choices to save (ATC-086). A type that is not in the list stays as it is, so an old
 * version of the website never changes a type it does not know.
 */
public record SavePreferencesRequest(@NotEmpty(message = "Choose at least one kind of notification.") @Size(max = 50,
		message = "Send each kind of notification only once.") List<@NotNull @Valid Choice> choices) {

	public record Choice(@NotNull(message = "Say which kind of notification.") NotificationType type,
			@NotNull(message = "Choose yes or no.") Boolean inApp) {

	}

}
