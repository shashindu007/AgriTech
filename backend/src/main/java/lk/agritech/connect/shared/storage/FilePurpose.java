package lk.agritech.connect.shared.storage;

/**
 * What a file is for. A module accepts only files that were uploaded for its own purpose,
 * so a private document can never end up on a public page by a wrong ID.
 */
public enum FilePurpose {

	PROFILE_PHOTO,

	/** A photo of a crop record (ATC-023). */
	CROP_PHOTO,

	/** A photo of produce for sale (ATC-059). */
	LISTING_PHOTO,

	/** A photo of a product of an agro-dealer (ATC-078). */
	PRODUCT_PHOTO,

	/** For administrators only, to check a dealer or officer (ATC-008). */
	VERIFICATION_DOCUMENT

}
