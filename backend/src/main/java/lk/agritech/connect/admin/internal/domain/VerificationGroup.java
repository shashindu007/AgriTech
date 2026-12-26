package lk.agritech.connect.admin.internal.domain;

import java.util.List;

/**
 * The verification queues: who sells inputs or gives advice (ATC-090), farmers, who sell
 * produce, and buyers (ATC-091).
 */
public enum VerificationGroup {

	DEALER_OFFICER("DEALER", "OFFICER"),

	FARMER("FARMER"),

	BUYER("BUYER");

	private final List<String> roles;

	VerificationGroup(String... roles) {
		this.roles = List.of(roles);
	}

	public List<String> roles() {
		return this.roles;
	}

}
