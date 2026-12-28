package lk.agritech.connect.admin.internal.domain;

import java.util.List;

/**
 * The two verification queues: who sells inputs or gives advice (ATC-090), and buyers
 * (ATC-091).
 */
public enum VerificationGroup {

	DEALER_OFFICER("DEALER", "OFFICER"),

	BUYER("BUYER");

	private final List<String> roles;

	VerificationGroup(String... roles) {
		this.roles = List.of(roles);
	}

	public List<String> roles() {
		return this.roles;
	}

}
