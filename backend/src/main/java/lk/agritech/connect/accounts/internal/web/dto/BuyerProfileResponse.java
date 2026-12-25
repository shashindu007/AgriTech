package lk.agritech.connect.accounts.internal.web.dto;

/**
 * The signed-in buyer's own profile (ATC-007).
 *
 * @param fullName the name of the person
 * @param profile the saved details; the phone number starts with {@code +94}
 * @param verification whether the buyer is verified
 */
public record BuyerProfileResponse(String fullName, BuyerDetails profile, VerificationResponse verification) {

}
