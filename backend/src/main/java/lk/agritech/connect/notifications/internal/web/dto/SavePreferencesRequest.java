package lk.agritech.connect.notifications.internal.web.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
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

	/**
	 * @param email whether to send an email too; without it the saved choice stays
	 * @param push whether to send it to the browsers of the user too; without it the
	 * saved choice stays
	 */
	public record Choice(@NotNull(message = "Say which kind of notification.") NotificationType type,
			@NotNull(message = "Choose yes or no.") Boolean inApp, @Schema(nullable = true) Boolean email,
			@Schema(nullable = true) Boolean push) {

	}

}
