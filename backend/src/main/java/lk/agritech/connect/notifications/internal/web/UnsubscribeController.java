package lk.agritech.connect.notifications.internal.web;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import lk.agritech.connect.notifications.internal.service.UnsubscribeService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stops emails without signing in (ATC-087). Public on purpose: the page of the link in
 * an email calls it, and so does the "Unsubscribe" button of a mail program (RFC 8058).
 * Only a POST does something, so a program that opens every link to check it changes
 * nothing.
 */
@RestController
@RequestMapping("/api/notifications/unsubscribe")
@Tag(name = "notifications")
class UnsubscribeController {

	private final UnsubscribeService service;

	UnsubscribeController(UnsubscribeService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Stop all notification emails of the person with this code",
			description = "The code is in the link of each email. Works without signing in, and again and again. 404 "
					+ "when no email had this code.")
	void stop(@RequestParam @Size(max = 100) String code) {
		this.service.stopEmails(code);
	}

}
