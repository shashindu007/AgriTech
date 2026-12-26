package lk.agritech.connect.accounts.internal.service;

import lk.agritech.connect.accounts.SharedContact;
import lk.agritech.connect.accounts.internal.repository.PrivacyQueries;
import lk.agritech.connect.accounts.internal.repository.PrivacyQueries.ContactRow;
import lk.agritech.connect.accounts.internal.repository.PrivacyQueries.Sharing;
import lk.agritech.connect.accounts.internal.web.dto.PrivacyRequest;
import lk.agritech.connect.accounts.internal.web.dto.PrivacyResponse;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Privacy controls (ATC-006): what a user lets the people they trade with see. Private by
 * default. This is the only place that decides which contact details leave the accounts
 * module.
 */
@Service
public class PrivacyService {

	private final PrivacyQueries privacy;

	PrivacyService(PrivacyQueries privacy) {
		this.privacy = privacy;
	}

	@Transactional(readOnly = true)
	public PrivacyResponse get(long userId) {
		Sharing sharing = this.privacy.find(userId);
		return new PrivacyResponse(sharing.name(), sharing.phone(), sharing.email(), sharing.village(),
				sharedContact(userId));
	}

	@Transactional
	public PrivacyResponse save(long userId, PrivacyRequest request) {
		this.privacy.save(userId,
				new Sharing(request.shareName(), request.sharePhone(), request.shareEmail(), request.shareVillage()));
		return get(userId);
	}

	/** Only the details the user shares; nothing for an unknown or blocked account. */
	@Transactional(readOnly = true)
	public SharedContact sharedContact(long userId) {
		return this.privacy.contact(userId).map(PrivacyService::onlyShared).orElse(SharedContact.NOTHING);
	}

	static SharedContact onlyShared(ContactRow contact) {
		Sharing sharing = contact.sharing();
		return new SharedContact(sharing.name() ? contact.name() : null, sharing.phone() ? contact.phone() : null,
				sharing.email() ? contact.email() : null, sharing.village() ? contact.village() : null);
	}

}
