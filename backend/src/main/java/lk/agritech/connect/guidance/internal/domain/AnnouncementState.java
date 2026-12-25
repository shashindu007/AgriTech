package lk.agritech.connect.guidance.internal.domain;

/** Where an announcement is in its life (ATC-095). It follows from the days. */
public enum AnnouncementState {

	/** Its first day is still to come. */
	PLANNED,

	/** Users see it now. */
	SHOWN,

	/** Its last day is past, or an administrator ended it. */
	OVER

}
