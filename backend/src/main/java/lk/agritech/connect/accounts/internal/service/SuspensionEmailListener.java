package lk.agritech.connect.accounts.internal.service;

import java.util.function.Function;

import lk.agritech.connect.accounts.events.SuspensionLifted;
import lk.agritech.connect.accounts.events.UserSuspended;
import lk.agritech.connect.accounts.internal.repository.UserQueries;
import lk.agritech.connect.accounts.internal.repository.UserQueries.UserRow;
import lk.agritech.connect.shared.mail.Email;
import lk.agritech.connect.shared.mail.EmailSender;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/** Sends the emails about a suspension after it is saved (ATC-092). */
@Component
class SuspensionEmailListener {

	private final UserQueries users;

	private final EmailSender emails;

	SuspensionEmailListener(UserQueries users, EmailSender emails) {
		this.users = users;
		this.emails = emails;
	}

	@ApplicationModuleListener
	void on(UserSuspended event) {
		send(event.userId(), (user) -> SuspensionEmail.suspended(user, event.reason()));
	}

	@ApplicationModuleListener
	void on(SuspensionLifted event) {
		send(event.userId(), SuspensionEmail::lifted);
	}

	private void send(long userId, Function<UserRow, Email> text) {
		this.users.findById(userId).filter((user) -> user.email() != null).map(text).ifPresent(this.emails::send);
	}

}
