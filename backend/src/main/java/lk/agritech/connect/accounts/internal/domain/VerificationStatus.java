package lk.agritech.connect.accounts.internal.domain;

/**
 * How far the verification of a user in one role is (ATC-007, ATC-008). Only
 * {@link #APPROVED} counts as verified.
 */
public enum VerificationStatus {

	/** Never asked. */
	NONE,

	/** An administrator has not decided yet. */
	PENDING,

	APPROVED,

	/** Refused with a reason; the user can ask again. */
	REJECTED,

	/** Was approved before, but not any more; the user can ask again. */
	REMOVED

}
